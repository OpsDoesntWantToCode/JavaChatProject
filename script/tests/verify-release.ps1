<#
.SYNOPSIS
    Kiểm thử đóng gói độc lập (Clean-Room) cho Java Chat System.
    Tạo thư mục tạm ngoài repo, copy Server.jar, User.jar (& Admin.jar),
    cấu hình server.port=$TestPort không build lại JAR, kiểm tra Manifest,
    khởi chạy Server.jar, thực hiện TCP NDJSON handshake cho User + Admin và tùy chọn chạy Full E2E.
#>
param(
    [switch]$SkipBuild,
    [int]$TestPort = 18888,
    [string]$ServerConfigPath = "server.properties",
    [switch]$IncludeAdmin,
    [switch]$KeepWorkDir,
    [switch]$RunFullE2E
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

function Assert-JarMainClass {
    param(
        [string]$JarPath,
        [string]$ExpectedMainClass
    )
    $zip = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $manifestEntry = $zip.Entries | Where-Object { $_.FullName -eq "META-INF/MANIFEST.MF" }
        if ($null -eq $manifestEntry) {
            throw "$([System.IO.Path]::GetFileName($JarPath)) thiếu META-INF/MANIFEST.MF"
        }
        $reader = New-Object System.IO.StreamReader($manifestEntry.Open())
        try {
            $manifestText = $reader.ReadToEnd()
        } finally {
            $reader.Close()
        }
        if ($manifestText -notmatch ("Main-Class:\s*" + [regex]::Escape($ExpectedMainClass))) {
            throw "$([System.IO.Path]::GetFileName($JarPath)) Main-Class không phải $ExpectedMainClass"
        }
    } finally {
        $zip.Dispose()
    }
}

function Invoke-NdjsonHandshake {
    param(
        [int]$Port,
        [array]$Requests
    )
    $tcp = New-Object System.Net.Sockets.TcpClient("127.0.0.1", $Port)
    $tcp.ReceiveTimeout = 5000
    try {
        $stream = $tcp.GetStream()
        $utf8 = New-Object System.Text.UTF8Encoding($false)
        $writer = New-Object System.IO.StreamWriter($stream, $utf8)
        $reader = New-Object System.IO.StreamReader($stream, $utf8)
        foreach ($r in $Requests) {
            $json = ($r | ConvertTo-Json -Compress -Depth 6)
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
}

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
    $outLog = Join-Path $workDir "server-stdout.log"
    $errLog = Join-Path $workDir "server-stderr.log"
    try {
        Copy-Item $serverJar (Join-Path $workDir "Server.jar")
        Copy-Item $userJar (Join-Path $workDir "User.jar")
        if ($IncludeAdmin) {
            Copy-Item $adminJar (Join-Path $workDir "Admin.jar")
        }

        # Đổi hoặc bổ sung server.port=$TestPort trong server.properties của clean-room
        $replacedPort = $false
        $lines = New-Object System.Collections.Generic.List[string]
        foreach ($line in (Get-Content -Path $srcServerProps -Encoding UTF8)) {
            if ($line -match '^\s*server\.port\s*=') {
                $lines.Add("server.port=$TestPort")
                $replacedPort = $true
            } else {
                $lines.Add($line)
            }
        }
        if (-not $replacedPort) {
            $lines.Add("server.port=$TestPort")
        }
        [System.IO.File]::WriteAllLines((Join-Path $workDir "server.properties"), $lines, (New-Object System.Text.UTF8Encoding($false)))

        $clientProps = @"
server.host=127.0.0.1
server.port=$TestPort
connect.timeout.ms=5000
"@
        [System.IO.File]::WriteAllText((Join-Path $workDir "client.properties"), $clientProps, (New-Object System.Text.UTF8Encoding($false)))

        [System.IO.File]::WriteAllText((Join-Path $workDir "run-server.bat"), "@echo off`r`njava -Dfile.encoding=UTF-8 -jar Server.jar`r`n", [System.Text.Encoding]::ASCII)
        [System.IO.File]::WriteAllText((Join-Path $workDir "run-user.bat"), "@echo off`r`nstart `"`" javaw -Dfile.encoding=UTF-8 -jar User.jar`r`n", [System.Text.Encoding]::ASCII)
        if ($IncludeAdmin) {
            [System.IO.File]::WriteAllText((Join-Path $workDir "run-admin.bat"), "@echo off`r`nstart `"`" javaw -Dfile.encoding=UTF-8 -jar Admin.jar`r`n", [System.Text.Encoding]::ASCII)
        }

        Write-Host "[3/6] Kiểm tra Manifest của Server.jar, User.jar$(if ($IncludeAdmin) { ', Admin.jar' })..."
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        Assert-JarMainClass -JarPath (Join-Path $workDir "Server.jar") -ExpectedMainClass "server.ServerLauncher"
        Assert-JarMainClass -JarPath (Join-Path $workDir "User.jar") -ExpectedMainClass "user.UserLauncher"
        if ($IncludeAdmin) {
            Assert-JarMainClass -JarPath (Join-Path $workDir "Admin.jar") -ExpectedMainClass "admin.AdminLauncher"
        }

        Write-Host "[4/6] Khởi chạy Server.jar trên cổng $TestPort..."
        $serverProc = Start-Process -FilePath "java" -ArgumentList "-Dfile.encoding=UTF-8", "-jar", "Server.jar" -WorkingDirectory $workDir `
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
                Start-Sleep -Milliseconds 150
            }
        }
        if (-not $connected) {
            throw "Timeout chờ Server.jar mở cổng $TestPort"
        }

        Write-Host "[5/6] Thực hiện TCP NDJSON handshake User (AUTH_LOGIN -> DM_CONVERSATION_LIST -> AUTH_LOGOUT)..."
        $userSid = [Guid]::NewGuid().ToString()
        Invoke-NdjsonHandshake -Port $TestPort -Requests @(
            @{ action = "AUTH_LOGIN"; session_id = $userSid; payload = @{ username = "minh.dev"; password = "User@123"; clientType = "USER" } },
            @{ action = "DM_CONVERSATION_LIST"; session_id = $userSid; payload = $null },
            @{ action = "AUTH_LOGOUT"; session_id = $userSid; payload = $null }
        )

        if ($IncludeAdmin) {
            Write-Host "[5b/6] Thực hiện TCP NDJSON handshake Admin (AUTH_LOGIN -> ADMIN_USER_LIST -> AUTH_LOGOUT)..."
            $adminSid = [Guid]::NewGuid().ToString()
            Invoke-NdjsonHandshake -Port $TestPort -Requests @(
                @{ action = "AUTH_LOGIN"; session_id = $adminSid; payload = @{ username = "hai.admin"; password = "Admin@123"; clientType = "ADMIN" } },
                @{ action = "ADMIN_USER_LIST"; session_id = $adminSid; payload = @{ fullName = $null; username = $null; status = $null; sortBy = $null; sortDir = $null } },
                @{ action = "AUTH_LOGOUT"; session_id = $adminSid; payload = $null }
            )
        }

        if ($RunFullE2E) {
            Write-Host "[5c/6] Chạy bộ E2E Full Regression (SystemCriticalJourneysE2ETest)..."
            mvn test "-Dtest=SystemCriticalJourneysE2ETest" "-De2e.excludedGroups=" -q
            if ($LASTEXITCODE -ne 0) {
                throw "SystemCriticalJourneysE2ETest thất bại với exit code $LASTEXITCODE"
            }
        }

        Write-Host "[6/6] CLEAN-ROOM VERIFICATION PASSED (Port $TestPort)."
    } catch {
        $artifactDir = Join-Path $repoRoot "target\e2e-artifacts\verify-release"
        New-Item -ItemType Directory -Path $artifactDir -Force | Out-Null
        [System.IO.File]::WriteAllText((Join-Path $artifactDir "failure.txt"), $_.Exception.ToString(), [System.Text.Encoding]::UTF8)
        if (Test-Path $outLog) { Copy-Item $outLog (Join-Path $artifactDir "server-stdout.log") -Force }
        if (Test-Path $errLog) { Copy-Item $errLog (Join-Path $artifactDir "server-stderr.log") -Force }
        throw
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
