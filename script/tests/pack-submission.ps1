<#
.SYNOPSIS
    Đóng gói tệp ZIP nộp môn học Java Chat System sạch sẽ, đúng chuẩn.
    Bao gồm: src/, pom.xml, release/, script/database.sql, script/seed_demo.sql, git/
    (tùy chọn BaoCao.pdf nếu có), loại trừ script/tests/, target/, .git/ và bí mật thật.
#>
param(
    [string]$OutputPath = "target\JavaChatProject-submission.zip",
    [switch]$AllowMissingReport
)

$ErrorActionPreference = "Stop"
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path

Push-Location $repoRoot
try {
    $releaseDir = Join-Path $repoRoot "release"
    foreach ($reqFile in @(
        "pom.xml",
        "script\database.sql",
        "script\seed_demo.sql",
        "release\Server.jar",
        "release\Admin.jar",
        "release\User.jar",
        "release\run-server.bat",
        "release\run-admin.bat",
        "release\run-user.bat",
        "release\server.properties.example",
        "release\client.properties"
    )) {
        if (-not (Test-Path (Join-Path $repoRoot $reqFile))) {
            throw "Thiếu thành phần bắt buộc khi đóng gói nộp bài: $reqFile"
        }
    }

    if (Test-Path (Join-Path $releaseDir "server.properties")) {
        throw "NGHIÊM CẤM đóng gói release\server.properties chứa bí mật thật!"
    }

    $exampleContent = Get-Content (Join-Path $releaseDir "server.properties.example") -Raw -Encoding UTF8
    if ($exampleContent -notmatch "your_postgres_password_here" -or
        $exampleContent -notmatch "your_base64_encoded_256bit_kek_key_here") {
        throw "release\server.properties.example có dấu hiệu chứa thông số thật thay vì placeholder!"
    }

    $baoCao = Join-Path $repoRoot "BaoCao.pdf"
    if (-not (Test-Path $baoCao) -and -not $AllowMissingReport) {
        throw "Thiếu BaoCao.pdf. Truyền -AllowMissingReport nếu muốn đóng gói kiểm thử trước khi viết báo cáo."
    }

    $outFull = if ([System.IO.Path]::IsPathRooted($OutputPath)) { $OutputPath } else { Join-Path $repoRoot $OutputPath }
    $outParent = Split-Path -Parent $outFull
    if (-not (Test-Path $outParent)) { New-Item -ItemType Directory -Path $outParent -Force | Out-Null }
    if (Test-Path $outFull) { Remove-Item $outFull -Force }

    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [System.IO.Compression.ZipFile]::Open($outFull, [System.IO.Compression.ZipArchiveMode]::Create)
    try {
        function Add-ZipFile {
            param([string]$AbsPath, [string]$EntryName)
            [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $zip, $AbsPath, $EntryName.Replace('\', '/'), [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }

        function Add-ZipTree {
            param([string]$RelDir, [string[]]$ExcludeSubdirs = @())
            $base = Join-Path $repoRoot $RelDir
            if (-not (Test-Path $base)) { return }
            Get-ChildItem -Path $base -Recurse -File | ForEach-Object {
                $rel = $_.FullName.Substring($repoRoot.Length + 1).Replace('\', '/')
                foreach ($ex in $ExcludeSubdirs) {
                    if ($rel.StartsWith($ex)) { return }
                }
                if ($rel.EndsWith(".gitkeep") -or $rel.EndsWith(".log") -or $rel -eq "release/server.properties") { return }
                Add-ZipFile -AbsPath $_.FullName -EntryName $rel
            }
        }

        Add-ZipTree -RelDir "src"
        Add-ZipTree -RelDir "release"
        Add-ZipTree -RelDir "git"
        Add-ZipFile -AbsPath (Join-Path $repoRoot "pom.xml") -EntryName "pom.xml"
        Add-ZipFile -AbsPath (Join-Path $repoRoot "script\database.sql") -EntryName "script/database.sql"
        Add-ZipFile -AbsPath (Join-Path $repoRoot "script\seed_demo.sql") -EntryName "script/seed_demo.sql"
        if (Test-Path $baoCao) {
            Add-ZipFile -AbsPath $baoCao -EntryName "BaoCao.pdf"
        } else {
            Write-Warning "Chưa có BaoCao.pdf — đã bỏ qua theo -AllowMissingReport."
        }
    } finally {
        $zip.Dispose()
    }

    Write-Host "SUBMISSION_ZIP_CREATED=$outFull"
} finally {
    Pop-Location
}
