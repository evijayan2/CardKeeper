# Runs the Kards emulator UI tests on an Android emulator only.
# Builds the debug and test APKs, uses a running emulator or boots an AVD,
# runs the instrumentation tests (which reset vault state), and stops any
# emulator that this script started.

[CmdletBinding()]
param(
    [Alias('s')]
    [string]$Serial = $env:ANDROID_SERIAL,

    [Alias('a')]
    [string]$Avd = $(if ($env:CARDKEEPER_AVD) { $env:CARDKEEPER_AVD } else { $env:ANDROID_AVD }),

    [Alias('c')]
    [string]$Classes = $env:UI_TEST_CLASSES,

    [Alias('h')]
    [switch]$Help
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$RootDir = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$RunnerComponent = 'com.impactflowlabs.cardkeeper.test/androidx.test.runner.AndroidJUnitRunner'
$DefaultClasses = 'com.impactflowlabs.cardkeeper.ui.DynamicCardFlowsUiTest,com.impactflowlabs.cardkeeper.ui.StartupRetryUiTest,com.impactflowlabs.cardkeeper.ui.AppNavigationTest,com.impactflowlabs.cardkeeper.ui.ExportOptionsDialogTest,com.impactflowlabs.cardkeeper.ui.PinnedQuickActionsUiTest,com.impactflowlabs.cardkeeper.ui.monetization.ProTitleBadgeTest,com.impactflowlabs.cardkeeper.ui.monetization.ProUpgradeBottomSheetTest,com.impactflowlabs.cardkeeper.ui.SearchUiTest,com.impactflowlabs.cardkeeper.data.repository.DocumentSearchFtsInstrumentedTest,com.impactflowlabs.cardkeeper.billing.EntitlementCacheInstrumentedTest,com.impactflowlabs.cardkeeper.ui.NfcScanButtonUiTest,com.impactflowlabs.cardkeeper.ui.settings.RegionPackPreviewSheetTest,com.impactflowlabs.cardkeeper.ui.SettingsLanguageAndAutoLockUiTest,com.impactflowlabs.cardkeeper.ui.AutoLockBehaviorUiTest,com.impactflowlabs.cardkeeper.ui.DocumentDeepLinkUiTest'

if ([string]::IsNullOrWhiteSpace($Classes)) {
    $Classes = $DefaultClasses
}

$BootTimeout = if ($env:UI_TEST_BOOT_TIMEOUT) { [int]$env:UI_TEST_BOOT_TIMEOUT } else { 300 }
$LogcatPattern = $env:UI_TEST_LOGCAT_PATTERN

$script:Adb = ''
$script:EmulatorBin = ''
$script:TmpDir = ''
$script:EmulatorLog = ''
$script:StartedEmulator = $false
$script:EmulatorProcess = $null
$script:TargetSerial = $Serial

function Write-Step([string]$Message) {
    Write-Host "`n==> $Message"
}

function Fail([string]$Message) {
    Write-Error "ERROR: $Message" -ErrorAction Continue
    exit 1
}

function Show-Usage {
    @'
Usage: .\scripts\run-emulator-ui-tests.ps1 [options]

Runs the Kards emulator UI tests on an Android emulator only.

Options:
  -Serial, -s SERIAL    Use this running emulator (default: ANDROID_SERIAL).
  -Avd, -a NAME         Boot this AVD when no emulator is running
                        (default: CARDKEEPER_AVD, then the first AVD).
  -Classes, -c CLASSES  Comma-separated test classes (default: all emulator
                        UI test classes).
  -Help, -h             Show this help.

Environment:
  UI_TEST_HEADLESS=0        Show the emulator window (default: headless).
  UI_TEST_SKIP_BUILD=1      Reuse already built debug and test APKs.
  UI_TEST_BOOT_TIMEOUT=N    Boot wait in seconds (default: 300).
  UI_TEST_EXPECTED_COUNT=N  Fail unless N tests pass.
  UI_TEST_LOGCAT_PATTERN=R  Clear logcat before tests and print matching lines
                            afterwards (before stopping a started emulator).
'@ | Write-Host
}

$script:IsWindowsHost = ($env:OS -eq 'Windows_NT')

function Find-SdkTool([string]$Name, [string]$SubDir) {
    $exeName = if ($script:IsWindowsHost) { "$Name.exe" } else { $Name }
    $cmd = Get-Command $Name -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($cmd) { return $cmd.Source }

    $roots = @(
        $env:ANDROID_SDK_ROOT,
        $env:ANDROID_HOME,
        $(if ($env:LOCALAPPDATA) { Join-Path $env:LOCALAPPDATA 'Android\Sdk' }),
        $(if ($env:LOCALAPPDATA) { Join-Path $env:LOCALAPPDATA 'Android\sdk' }),
        (Join-Path $HOME 'Android\Sdk'),
        (Join-Path $HOME 'Library/Android/sdk'),
        '/usr/local/lib/android/sdk'
    ) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }

    foreach ($root in $roots) {
        $candidate = Join-Path (Join-Path $root $SubDir) $exeName
        if (Test-Path -LiteralPath $candidate -PathType Leaf) {
            return $candidate
        }
    }
    return $null
}

function Get-OnlineDevices {
    $lines = & $script:Adb devices 2>$null
    $result = @()
    foreach ($line in $lines) {
        $trimmed = "$line".Trim()
        if ($trimmed -match '^(\S+)\s+device$') {
            $result += $Matches[1]
        }
    }
    return $result
}

function Get-DeviceState([string]$DeviceSerial) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $out = & $script:Adb -s $DeviceSerial get-state 2>$null
        if ($LASTEXITCODE -ne 0 -or -not $out) { return '' }
        return ("$out").Trim()
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Test-IsEmulator([string]$DeviceSerial) {
    if ($DeviceSerial -notlike 'emulator-*') { return $false }
    if ((Get-DeviceState $DeviceSerial) -ne 'device') { return $false }
    $props = & $script:Adb -s $DeviceSerial shell 'getprop ro.kernel.qemu; getprop ro.boot.qemu' 2>$null
    foreach ($line in $props) {
        if ("$line".Trim() -eq '1') { return $true }
    }
    return $false
}

function Resolve-RunningEmulator {
    if (-not [string]::IsNullOrWhiteSpace($script:TargetSerial)) {
        if ((Get-DeviceState $script:TargetSerial) -ne 'device') {
            Fail "Emulator '$($script:TargetSerial)' is not connected. Start it or omit -Serial."
        }
        if (-not (Test-IsEmulator $script:TargetSerial)) {
            Fail "Refusing to run on '$($script:TargetSerial)': only Android emulators are allowed."
        }
        return
    }

    $emulators = @(Get-OnlineDevices | Where-Object { Test-IsEmulator $_ })
    if ($emulators.Count -gt 1) {
        Fail "More than one emulator is running ($($emulators -join ', ')). Select one with -Serial."
    }
    if ($emulators.Count -eq 1) {
        $script:TargetSerial = $emulators[0]
    }
}

function Get-AvdList {
    $out = & $script:EmulatorBin -list-avds 2>$null
    return @($out | ForEach-Object { "$_".Trim() } | Where-Object { $_ -ne '' })
}

function Resolve-Avd {
    if ([string]::IsNullOrWhiteSpace($script:EmulatorBin)) {
        Fail 'Android emulator command was not found. Install the Android emulator or add it to PATH.'
    }
    $avds = @(Get-AvdList)
    if ([string]::IsNullOrWhiteSpace($Avd)) {
        if ($avds.Count -eq 0) {
            Fail 'No Android virtual devices found. Create an AVD or start an emulator first.'
        }
        $script:AvdName = $avds[0]
        if ($avds.Count -gt 1) {
            Write-Step "Several AVDs exist; starting '$($script:AvdName)'. Pass -Avd NAME to choose another."
        }
    } else {
        $script:AvdName = $Avd
    }
    if ($avds -notcontains $script:AvdName) {
        Fail "AVD '$($script:AvdName)' was not found. Available AVDs: $($avds -join ', ')."
    }
}

function Start-TestEmulator([string]$AvdName) {
    $emuArgs = @('-avd', $AvdName, '-no-snapshot-save', '-no-boot-anim', '-no-audio')
    if ($env:CI -eq 'true' -or $env:UI_TEST_HEADLESS -ne '0') {
        $emuArgs += @('-no-window', '-gpu', 'swiftshader_indirect')
    }
    $before = @(Get-OnlineDevices)
    $script:EmulatorLog = Join-Path $script:TmpDir 'emulator.log'
    $emulatorErrLog = Join-Path $script:TmpDir 'emulator.err.log'
    Write-Step "Starting emulator AVD '$AvdName'..."
    $script:EmulatorProcess = Start-Process `
        -FilePath $script:EmulatorBin `
        -ArgumentList $emuArgs `
        -RedirectStandardOutput $script:EmulatorLog `
        -RedirectStandardError $emulatorErrLog `
        -NoNewWindow `
        -PassThru
    $script:StartedEmulator = $true

    $deadline = (Get-Date).AddSeconds(120)
    while ((Get-Date) -lt $deadline) {
        if ($script:EmulatorProcess.HasExited) {
            Show-EmulatorLogTail
            Fail 'Emulator exited before it registered with adb.'
        }
        $candidate = Get-OnlineDevices |
            Where-Object { $_ -like 'emulator-*' -and ($before -notcontains $_) } |
            Select-Object -First 1
        if ($candidate) {
            $script:TargetSerial = $candidate
            return
        }
        Start-Sleep -Seconds 1
    }
    Show-EmulatorLogTail
    Fail "Emulator AVD '$AvdName' did not register with adb within 120s."
}

function Show-EmulatorLogTail {
    if ($script:EmulatorLog -and (Test-Path -LiteralPath $script:EmulatorLog)) {
        Get-Content -LiteralPath $script:EmulatorLog -Tail 40 | ForEach-Object { Write-Host $_ }
    }
}

function Wait-ForBoot {
    $deadline = (Get-Date).AddSeconds($BootTimeout)
    Write-Step "Waiting for emulator $($script:TargetSerial) to finish booting..."
    while ((Get-Date) -lt $deadline) {
        if ($script:StartedEmulator -and $script:EmulatorProcess.HasExited) {
            Show-EmulatorLogTail
            Fail 'Emulator exited before boot completed.'
        }
        $booted = (& $script:Adb -s $script:TargetSerial shell getprop sys.boot_completed 2>$null | Out-String).Trim()
        if ($booted -eq '1') {
            $pkg = (& $script:Adb -s $script:TargetSerial shell pm path android 2>$null | Out-String).Trim()
            if ($pkg -like 'package:*') {
                Wait-ForLauncher
                # Best effort for default AVD keyguards. Secure PINs are not changed.
                & $script:Adb -s $script:TargetSerial shell input keyevent 224 *> $null
                & $script:Adb -s $script:TargetSerial shell wm dismiss-keyguard *> $null
                & $script:Adb -s $script:TargetSerial shell input keyevent 82 *> $null
                return
            }
        }
        Start-Sleep -Seconds 2
    }
    Fail "Timed out after ${BootTimeout}s waiting for emulator $($script:TargetSerial) to boot."
}

# Cold boots are CPU-heavy: System UI and the launcher often ANR right after boot.
# Wait for the launcher to show before tests start, so the test process is not killed.
function Wait-ForLauncher {
    $deadline = (Get-Date).AddSeconds(90)
    while ((Get-Date) -lt $deadline) {
        $activities = & $script:Adb -s $script:TargetSerial shell dumpsys activity activities 2>$null
        if (($activities | Out-String) -match 'topResumedActivity=') {
            return
        }
        Start-Sleep -Seconds 2
    }
}

function Build-Apks {
    if ($env:UI_TEST_SKIP_BUILD -eq '1') {
        Write-Step 'Skipping APK build (UI_TEST_SKIP_BUILD=1).'
        return
    }
    Write-Step 'Building debug and instrumentation APKs...'
    $prevCi = $env:CI
    Push-Location $RootDir
    try {
        $env:CI = 'true'
        $gradlew = if ($script:IsWindowsHost) { '.\gradlew.bat' } else { './gradlew' }
        & $gradlew ':app:assembleDebug' ':app:assembleDebugAndroidTest' '--console=plain'
        if ($LASTEXITCODE -ne 0) {
            Fail "Gradle build failed with exit code $LASTEXITCODE."
        }
    } finally {
        Pop-Location
        $env:CI = $prevCi
    }
}

function Install-Apk([string]$ApkPath) {
    if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
        Fail "Missing APK: $ApkPath. Build the APKs first."
    }
    Write-Step "Installing $(Split-Path -Leaf $ApkPath) on $($script:TargetSerial)..."
    $output = (& $script:Adb -s $script:TargetSerial install -r -t $ApkPath 2>&1 | Out-String)
    if ($LASTEXITCODE -ne 0 -or $output -notmatch 'Success') {
        Write-Host $output
        Fail "Failed to install $ApkPath."
    }
}

function Show-TestSummary([string]$CleanText) {
    $results = New-Object System.Collections.Generic.List[object]
    $current = @{}
    $inStack = $false
    $stackLines = New-Object System.Collections.Generic.List[string]

    foreach ($line in ($CleanText -split "`n")) {
        if ($line -match '^INSTRUMENTATION_STATUS:\s*(\w+)=(.*)$') {
            $key = $Matches[1]
            $val = $Matches[2]
            if ($key -eq 'stack') {
                $inStack = $true
                $stackLines.Clear()
                $stackLines.Add($val)
            } else {
                $inStack = $false
                $current[$key] = $val
            }
        } elseif ($line -match '^INSTRUMENTATION_STATUS_CODE:\s*(-?\d+)$') {
            $inStack = $false
            $code = [int]$Matches[1]
            $className = if ($current.ContainsKey('class')) { $current['class'] } else { '' }
            $testName = if ($current.ContainsKey('test')) { $current['test'] } else { '' }
            if ($code -ne 1 -and $className -and $testName) {
                $outcome = switch ($code) {
                    0  { 'PASS' }
                    -3 { 'SKIP' }
                    -4 { 'SKIP' }
                    default { 'FAIL' }
                }
                $firstError = ($stackLines | Where-Object { -not [string]::IsNullOrWhiteSpace($_) } | Select-Object -First 2) -join ' | '
                $results.Add([pscustomobject]@{
                    Class   = $className
                    Short   = ($className -split '\.')[-1]
                    Test    = $testName
                    Outcome = $outcome
                    Error   = $firstError
                })
            }
            $current = @{}
            $stackLines.Clear()
        } elseif ($inStack) {
            $stackLines.Add($line)
        }
    }

    if ($results.Count -eq 0) {
        return
    }

    Write-Step 'UI Test Summary'
    $rows = @()
    foreach ($group in ($results | Group-Object -Property Class)) {
        $total = $group.Count
        $passed = @($group.Group | Where-Object { $_.Outcome -eq 'PASS' }).Count
        $failed = @($group.Group | Where-Object { $_.Outcome -eq 'FAIL' }).Count
        $skipped = @($group.Group | Where-Object { $_.Outcome -eq 'SKIP' }).Count
        $status = if ($failed -gt 0) { 'FAIL' } elseif ($skipped -eq $total) { 'SKIP' } else { 'PASS' }
        $rows += [pscustomobject]@{
            Class   = ($group.Name -split '\.')[-1]
            Total   = $total
            Passed  = $passed
            Failed  = $failed
            Skipped = $skipped
            Status  = $status
        }
    }

    $totalAll = $results.Count
    $passedAll = @($results | Where-Object { $_.Outcome -eq 'PASS' }).Count
    $failedAll = @($results | Where-Object { $_.Outcome -eq 'FAIL' }).Count
    $skippedAll = @($results | Where-Object { $_.Outcome -eq 'SKIP' }).Count
    $rows += [pscustomobject]@{
        Class   = 'TOTAL'
        Total   = $totalAll
        Passed  = $passedAll
        Failed  = $failedAll
        Skipped = $skippedAll
        Status  = if ($failedAll -gt 0) { 'FAIL' } else { 'PASS' }
    }

    $rows | Format-Table -AutoSize | Out-String | ForEach-Object { Write-Host $_.TrimEnd() }

    $durationMatch = [regex]::Match($CleanText, '(?m)^Time:\s*([0-9.]+)')
    if ($durationMatch.Success) {
        Write-Host "Elapsed: $($durationMatch.Groups[1].Value)s"
    }

    $failures = @($results | Where-Object { $_.Outcome -eq 'FAIL' })
    if ($failures.Count -gt 0) {
        Write-Step "Failed Tests ($($failures.Count))"
        $failures | ForEach-Object {
            [pscustomobject]@{
                Class = $_.Short
                Test  = $_.Test
                Error = if ($_.Error.Length -gt 120) { $_.Error.Substring(0, 120) + '...' } else { $_.Error }
            }
        } | Format-Table -AutoSize -Wrap | Out-String | ForEach-Object { Write-Host $_.TrimEnd() }
    }
}

function Invoke-UiTests {
    Write-Step "Running UI tests on $($script:TargetSerial) (tests reset vault state)..."
    $status = 0
    $cleanText = ''
    for ($attempt = 1; $attempt -le 2; $attempt++) {
        if (-not [string]::IsNullOrWhiteSpace($LogcatPattern)) {
            & $script:Adb -s $script:TargetSerial logcat -c *> $null
        }

        $outputLines = & $script:Adb -s $script:TargetSerial shell am instrument -w -r -e class $Classes $RunnerComponent 2>&1
        $status = $LASTEXITCODE
        $cleanText = ($outputLines | ForEach-Object { "$_".Replace("`r", '') }) -join "`n"
        if ($attempt -eq 1 -and $cleanText -match 'Process crashed' -and
            $cleanText -notmatch '(?m)^INSTRUMENTATION_STATUS:') {
            Write-Step 'Test process crashed before the first test started; waiting 20s and retrying once.'
            Start-Sleep -Seconds 20
            continue
        }
        break
    }
    Write-Host $cleanText

    if (-not [string]::IsNullOrWhiteSpace($LogcatPattern)) {
        Write-Step "Logcat lines matching '$LogcatPattern':"
        & $script:Adb -s $script:TargetSerial logcat -d 2>$null |
            ForEach-Object { "$_".Replace("`r", '') } |
            Select-String -Pattern $LogcatPattern |
            ForEach-Object { Write-Host $_.Line }
    }

    Show-TestSummary $cleanText

    if ($status -ne 0) {
        Fail "Instrumentation command failed with exit code $status."
    }
    if ($cleanText -match '(?m)^(FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED)' -or
        $cleanText -match 'Process crashed') {
        Fail "UI tests failed on $($script:TargetSerial)."
    }
    if ($cleanText -notmatch '(?m)^OK \(([1-9][0-9]*) tests?\)$') {
        Fail "UI tests did not report OK on $($script:TargetSerial)."
    }
    $okMatches = [regex]::Matches($cleanText, '(?m)^OK \((\d+) tests?\)$')
    $actual = $okMatches[$okMatches.Count - 1].Groups[1].Value
    if (-not [string]::IsNullOrWhiteSpace($env:UI_TEST_EXPECTED_COUNT) -and
        $actual -ne $env:UI_TEST_EXPECTED_COUNT) {
        Fail "Expected $($env:UI_TEST_EXPECTED_COUNT) passing tests, but $actual passed."
    }
    Write-Step "UI tests passed: OK ($actual tests)."
}

function Invoke-Cleanup {
    if ($script:StartedEmulator) {
        if (-not [string]::IsNullOrWhiteSpace($script:TargetSerial)) {
            Write-Step "Stopping emulator $($script:TargetSerial)..."
            & $script:Adb -s $script:TargetSerial emu kill *> $null
            for ($i = 0; $i -lt 30; $i++) {
                if ((Get-DeviceState $script:TargetSerial) -ne 'device') { break }
                Start-Sleep -Seconds 1
            }
        }
        if ($script:EmulatorProcess -and -not $script:EmulatorProcess.HasExited) {
            Stop-Process -Id $script:EmulatorProcess.Id -Force -ErrorAction SilentlyContinue
        }
    }
    if ($script:TmpDir -and (Test-Path -LiteralPath $script:TmpDir)) {
        Remove-Item -LiteralPath $script:TmpDir -Recurse -Force -ErrorAction SilentlyContinue
    }
}

if ($Help) {
    Show-Usage
    exit 0
}
if ([string]::IsNullOrWhiteSpace($Classes)) {
    Fail 'Test classes must not be empty.'
}

$script:Adb = Find-SdkTool 'adb' 'platform-tools'
if ([string]::IsNullOrWhiteSpace($script:Adb)) {
    Fail 'adb was not found. Install Android platform-tools and add adb to PATH.'
}
$script:EmulatorBin = Find-SdkTool 'emulator' 'emulator'
$script:TmpDir = Join-Path ([System.IO.Path]::GetTempPath()) "kards-ui-tests.$([System.Guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Path $script:TmpDir -Force | Out-Null

try {
    Resolve-RunningEmulator
    if ([string]::IsNullOrWhiteSpace($script:TargetSerial)) {
        Resolve-Avd
        Start-TestEmulator $script:AvdName
    }
    Write-Step "Using emulator $($script:TargetSerial)."
    Wait-ForBoot
    Build-Apks
    Install-Apk (Join-Path $RootDir 'app\build\outputs\apk\debug\app-debug.apk')
    Install-Apk (Join-Path $RootDir 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk')
    Invoke-UiTests
} finally {
    Invoke-Cleanup
}
