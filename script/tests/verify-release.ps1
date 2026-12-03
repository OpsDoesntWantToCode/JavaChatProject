<#
.SYNOPSIS
    Kiểm thử đóng gói độc lập (Clean-Room) cho Java Chat System.
    Tạo thư mục tạm ngoài repo, copy Server.jar & User.jar, đổi server.port sang $TestPort
    không build lại JAR, khởi chạy Server.jar và thực hiện TCP NDJSON handshake thật.
#>
param(
    [switch]$SkipBuild,
    [int]$TestPort = 18888,
    [string]$ServerConfigPath = "server.properties",
    [switch]$IncludeAdmin,
    [switch]$KeepWorkDir
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

Push-Location $repoRoot
try {
    if (-not $SkipBuild) {
        Write-Host "[1/6] Đóng gói fat JARs (mvn package -DskipTests)..."
        mvn package -DskipTests -q
        if ($LASTEXITCODE -ne 0) {
            throw "mvn package thất bại với exit code $LASTEXITCODE"
        }
    }

    $serverJar = Join-Path $repoRoot "target\Server.jar"
    $userJar = Join-Path $repoRoot "target\User.jar"
    $adminJar = Join-Path $repoRoot "target\Admin.jar"
    if (-not (Test-Path $serverJar)) { throw "Không tìm thấy $serverJar" }
    if (-not (Test-Path $userJar)) { throw "Không tìm thấy $userJar" }
    if ($IncludeAdmin -and -not (Test-Path $adminJar)) { throw "Không tìm thấy $adminJar" }

    $srcServerProps = if ([System.IO.Path]::IsPathRooted($ServerConfigPath)) {
        $ServerConfigPath
    } else {
        Join-Path $repoRoot $ServerConfigPath
    }
    if (-not (Test-Path $srcServerProps)) {
        throw "Không tìm thấy tệp cấu hình server: $srcServerProps"
    }

    $workDir = Join-Path $env:TEMP ("javachat-cleanroom-" + (Get-Date -Format "yyyyMMddHHmmss"))
    New-Item -ItemType Directory -Path $workDir -Force | Out-Null
    Write-Host "[2/6] Chuẩn bị thư mục clean-room ngoài repo: $workDir"

    $serverProc = $null
    try {
        Copy-Item $serverJar (Join-Path $workDir "Server.jar")
        Copy-Item $userJar (Join-Path $workDir "User.jar")
        if ($IncludeAdmin) {
            Copy-Item $adminJar (Join-Path $workDir "Admin.jar")
        }

        # Đổi server.port sang $TestPort trong server.properties của clean-room (không build lại JAR)
        $lines = Get-Content -Path $srcServerProps -Encoding UTF8 | ForEach-Object {
            if ($_ -match '^\s*server\.port\s*=') { "server.port=$TestPort" } else { $_ }
        }
        [System.IO.File]::WriteAllLines((Join-Path $workDir "server.properties"), $lines, (New-Object System.Text.UTF8Encoding($false)))

        $clientProps = @"
server.host=127.0.0.1
server.port=$TestPort
connect.timeout.ms=5000
"@
        [System.IO.File]::WriteAllText((Join-Path $workDir "client.properties"), $clientProps, (New-Object System.Text.UTF8Encoding($false)))

        [System.IO.File]::WriteAllText((Join-Path $workDir "run-server.bat"), "@echo off`r`njava -jar Server.jar`r`n", [System.Text.Encoding]::ASCII)
        [System.IO.File]::WriteAllText((Join-Path $workDir "run-user.bat"), "@echo off`r`nstart `"`" javaw -jar User.jar`r`n", [System.Text.Encoding]::ASCII)

        Write-Host "[3/6] Kiểm tra Manifest của User.jar..."
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        $zip = [System.IO.Compression.ZipFile]::OpenRead((Join-Path $workDir "User.jar"))
        try {
            $manifestEntry = $zip.Entries | Where-Object { $_.FullName -eq "META-INF/MANIFEST.MF" }
            if ($null -eq $manifestEntry) { throw "User.jar thiếu META-INF/MANIFEST.MF" }
            $reader = New-Object System.IO.StreamReader($manifestEntry.Open())
            $manifestText = $reader.ReadToEnd()
            $reader.Close()
            if ($manifestText -notmatch "Main-Class:\s*user\.UserLauncher") {
                throw "User.jar Main-Class không phải user.UserLauncher"
            }
        } finally {
            $zip.Dispose()
        }

        if ($IncludeAdmin) {
            $azip = [System.IO.Compression.ZipFile]::OpenRead((Join-Path $workDir "Admin.jar"))
            try {
                $amEntry = $azip.Entries | Where-Object { $_.FullName -eq "META-INF/MANIFEST.MF" }
                $ar = New-Object System.IO.StreamReader($amEntry.Open())
                $amText = $ar.ReadToEnd()
                $ar.Close()
                if ($amText -notmatch "Main-Class:\s*admin\.AdminLauncher") {
                    throw "Admin.jar Main-Class không phải admin.AdminLauncher"
                }
            } finally {
                $azip.Dispose()
            }
        }

        Write-Host "[4/6] Khởi chạy Server.jar trên cổng $TestPort..."
        $outLog = Join-Path $workDir "server-stdout.log"
        $errLog = Join-Path $workDir "server-stderr.log"
        $serverProc = Start-Process -FilePath "java" -ArgumentList "-jar", "Server.jar" -WorkingDirectory $workDir `
            -RedirectStandardOutput $outLog -RedirectStandardError $errLog -PassThru -WindowStyle Hidden

        $connected = $false
        $deadline = (Get-Date).AddSeconds(12)
        while ((Get-Date) -lt $deadline) {
            if ($serverProc.HasExited) {
                $err = if (Test-Path $errLog) { Get-Content $errLog -Raw } else { "" }
                throw "Server.jar thoát sớm với code $($serverProc.ExitCode): $err"
            }
            try {
                $probe = New-Object System.Net.Sockets.TcpClient
                $probe.Connect("127.0.0.1", $TestPort)
                $probe.Close()
                $connected = $true
                break
            } catch {
                Start-Sleep -Milliseconds 250
            }
        }
        if (-not $connected) {
            throw "Timeout chờ Server.jar mở cổng $TestPort"
        }

        Write-Host "[5/6] Thực hiện TCP NDJSON handshake (AUTH_LOGIN -> DM_CONVERSATION_LIST -> AUTH_LOGOUT)..."
        $tcp = New-Object System.Net.Sockets.TcpClient("127.0.0.1", $TestPort)
        $tcp.ReceiveTimeout = 5000
        try {
            $stream = $tcp.GetStream()
            $utf8 = New-Object System.Text.UTF8Encoding($false)
            $writer = New-Object System.IO.StreamWriter($stream, $utf8)
            $reader = New-Object System.IO.StreamReader($stream, $utf8)
            $sid = [Guid]::NewGuid().ToString()

            $reqs = @(
                @{ action = "AUTH_LOGIN"; session_id = $sid; payload = @{ username = "minh.dev"; password = "User@123"; clientType = "USER" } },
                @{ action = "DM_CONVERSATION_LIST"; session_id = $sid; payload = $null },
                @{ action = "AUTH_LOGOUT"; session_id = $sid; payload = $null }
            )

            foreach ($r in $reqs) {
                $json = ($r | ConvertTo-Json -Compress -Depth 5)
                $writer.WriteLine($json)
                $writer.Flush()
                $respLine = $reader.ReadLine()
                if ([string]::IsNullOrWhiteSpace($respLine)) {
                    throw "Không nhận được phản hồi cho $($r.action)"
                }
                $resp = $respLine | ConvertFrom-Json
                if ($resp.status -ne "SUCCESS") {
                    throw "$($r.action) thất bại: $($resp.error)"
                }
                Write-Host "  PASS $($r.action) -> status=SUCCESS"
            }
        } finally {
            $tcp.Close()
        }

        Write-Host "[6/6] CLEAN-ROOM VERIFICATION PASSED (Port $TestPort)."
    } finally {
        if ($null -ne $serverProc -and -not $serverProc.HasExited) {
            Stop-Process -Id $serverProc.Id -Force -ErrorAction SilentlyContinue
            $serverProc.WaitForExit(3000) | Out-Null
        }
        if (-not $KeepWorkDir -and (Test-Path $workDir)) {
            Remove-Item -Path $workDir -Recurse -Force -ErrorAction SilentlyContinue
        }
    }
} finally {
    Pop-Location
}
