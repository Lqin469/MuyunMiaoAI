# 沐云杪AI 一键环境检查/初始化（Windows PowerShell 5.1+）
# 用法：powershell -ExecutionPolicy Bypass -File scripts/bootstrap.ps1 [-Check] [-Download] [-VerifyAssets] [-SkipBuild]
param([switch]$Check, [switch]$Download, [switch]$VerifyAssets, [switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$cfg = Get-Content (Join-Path $root 'dev-env.json') -Raw -Encoding UTF8 | ConvertFrom-Json
function Info($m) { Write-Host "  $m" }
function Ok($m) { Write-Host "  [OK] $m" -ForegroundColor Green }
function Miss($m) { Write-Host "  [MISS] $m" -ForegroundColor Yellow }

function Download-WithRetry($dest, $urls) {
  $dir = Split-Path -Parent $dest
  if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir -Force | Out-Null }
  $part = "$dest.part"
  foreach ($url in $urls) {
    if (-not $url) { continue }
    for ($i = 1; $i -le 3; $i++) {
      Info "下载（第 $i/3 次）：$url"
      try {
        if (Test-Path $part) {
          $req = [System.Net.HttpWebRequest]::Create($url)
          $req.AddRange([long](Get-Item $part).Length)
          $resp = $req.GetResponse()
          $in = $resp.GetResponseStream()
          $out = [System.IO.File]::Open($part, 'Append')
          $in.CopyTo($out); $out.Close(); $in.Close(); $resp.Close()
        } else {
          Invoke-WebRequest -Uri $url -OutFile $part -UseBasicParsing -TimeoutSec 900
        }
        if ((Test-Path $part) -and ((Get-Item $part).Length -gt 0)) { Move-Item -Force $part $dest; return $true }
      } catch { Info "失败：$($_.Exception.Message)" }
      Start-Sleep -Seconds ($i * 2)
    }
  }
  return $false
}

$fail = 0
Write-Host '== 1. 必要资源与内置模块 =='
if ($VerifyAssets) { $Check = $true }
foreach ($f in $cfg.requiredAssets) {
  $p = Join-Path $root $f
  if ((Test-Path $p) -and ((Get-Item $p).Length -gt 0)) { Ok "$f ($((Get-Item $p).Length) bytes)" } else { Miss "$f（缺失或为空）"; $fail = 1 }
}
try {
  $null = Get-Content (Join-Path $root 'app/src/main/assets/models.json') -Raw -Encoding UTF8 | ConvertFrom-Json
  Ok '模型元数据目录 JSON 可解析'
} catch { Miss 'app/src/main/assets/models.json 非法'; $fail = 1 }
if ($VerifyAssets) { if ($fail -eq 0) { Ok '资源完整' }; exit $fail }

Write-Host '== 2. JDK 17 =='
$javaHomeFound = $null
$candidates = @($env:JAVA_HOME, 'C:/Users/admin/.jdks/jbr-17.0.14', "$env:USERPROFILE/.jdks/jbr-17.0.14") + $cfg.jdk.hints
foreach ($c in $candidates) {
  if (-not $c) { continue }
  if (Test-Path (Join-Path $c 'bin/java.exe')) { $javaHomeFound = $c; Ok "JAVA_HOME=$c"; break }
}
if (-not $javaHomeFound) {
  Miss '未找到 JDK 17'
  if ($Download) {
    $zip = Join-Path $root '.tools/jdk17.zip'
    if (Download-WithRetry $zip $cfg.jdk.mirrors) {
      Expand-Archive -Path $zip -DestinationPath (Join-Path $root '.tools/jdk17') -Force
      $javaExe = Get-ChildItem (Join-Path $root '.tools/jdk17') -Recurse -Filter java.exe | Where-Object { $_.DirectoryName -match 'bin$' } | Select-Object -First 1
      if ($javaExe) { $javaHomeFound = $javaExe.Directory.Parent.FullName; Ok "已下载 JDK：$javaHomeFound" }
    }
  }
  if (-not $javaHomeFound) { Info '手动修复：安装 JDK 17 并设置 JAVA_HOME；或加 -Download 从镜像下载'; $fail = 1 }
}

Write-Host '== 3. Gradle 8.14 =='
$gv = $cfg.gradle.version
$gradleBin = $null
$gCandidates = @()
$gc = Get-Command gradle -ErrorAction SilentlyContinue
if ($gc) { $gCandidates += $gc.Source }
$gCandidates += @("$root/.tools/gradle-$gv/bin/gradle.bat", "$root/.tools/gradle-$gv/bin/gradle")
$gCandidates += Get-ChildItem "$env:USERPROFILE/.gradle/wrapper/dists" -Recurse -Filter 'gradle.bat' -ErrorAction SilentlyContinue | Where-Object { $_.FullName -match "gradle-$gv" } | Select-Object -ExpandProperty FullName
foreach ($c in $gCandidates) { if ($c -and (Test-Path $c)) { $gradleBin = $c; Ok "Gradle: $c"; break } }
if (-not $gradleBin) {
  Miss "未找到 Gradle $gv"
  if ($Download) {
    $zip = Join-Path $root ".tools/gradle-$gv-all.zip"
    if (Download-WithRetry $zip $cfg.gradle.mirrors) {
      Expand-Archive -Path $zip -DestinationPath (Join-Path $root '.tools') -Force
      foreach ($c in @("$root/.tools/gradle-$gv/bin/gradle.bat", "$root/.tools/gradle-$gv/bin/gradle")) {
        if (Test-Path $c) { $gradleBin = $c; Ok "已下载 Gradle：$c"; break }
      }
    }
  }
  if (-not $gradleBin) { Info "手动修复：运行 -Download 或下载 $($cfg.gradle.downloadUrl) 解压到 .tools"; $fail = 1 }
}

Write-Host '== 4. Android SDK =='
$sdk = $null
$sdkCandidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT, 'C:/Users/admin/AppData/Local/Android/Sdk', "$env:LOCALAPPDATA/Android/Sdk") + $cfg.androidSdk.hints
$lp = Join-Path $root 'local.properties'
if (Test-Path $lp) {
  $line = Get-Content $lp | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
  if ($line) { $sdkCandidates = @(($line -split '=', 2)[1].Replace('\\', '/')) + $sdkCandidates }
}
foreach ($c in $sdkCandidates) {
  if (-not $c) { continue }
  if ((Test-Path (Join-Path $c "platforms/android-$($cfg.androidSdk.compileSdk)")) -and (Test-Path (Join-Path $c 'build-tools'))) {
    $sdk = $c; Ok "Android SDK: $c"; break
  }
}
if (-not $sdk) {
  Miss "未找到包含 platforms/android-$($cfg.androidSdk.compileSdk) 的 Android SDK"
  Info "手动修复：安装 Android SDK 并设置 ANDROID_HOME；镜像：$($cfg.androidSdk.downloadUrls -join ' , ')"
  $fail = 1
} elseif (-not (Test-Path $lp)) {
  Set-Content -Path $lp -Value "sdk.dir=$($sdk.Replace('\', '/'))" -Encoding ASCII
  Info '已写入 local.properties 的 sdk.dir'
}

Write-Host '== 5. 模型/资源下载配置 =='
if (Test-Path (Join-Path $root $cfg.modelResources.sourcesConfig)) {
  Ok '镜像源配置存在（models.dev → jsDelivr → GitHub Raw，失败回退内置 models.json）'
} else {
  Miss '缺少 model_sources.json'; $fail = 1
}

if ($fail -eq 0 -and -not $Check -and -not $SkipBuild -and $gradleBin) {
  Write-Host '== 6. 编译验证（:app:compileDebugKotlin --offline）=='
  $env:JAVA_HOME = $javaHomeFound
  & $gradleBin ':app:compileDebugKotlin' '--offline' '-Pandroid.overridePathCheck=true' '--console=plain'
  if ($LASTEXITCODE -eq 0) { Ok '编译通过，已进入可开发状态' } else {
    Miss '离线编译失败：依赖缓存缺失时先联网编译一次（settings.gradle.kts 已配置国内镜像并回退官方源）'; $fail = 1
  }
}
if ($fail -eq 0) { Write-Host '环境就绪'; exit 0 } else { Write-Host '环境尚未就绪：请按 [MISS] 提示修复（模型/资源已随仓库提交，无需额外下载）'; exit 1 }
