$RootPath = "."
$SearchTerm = "vijay"
$ReplaceTerm = "impactflowlabs"
$SkipDirs = @("\\build(\\|$)", "\\\.gradle(\\|$)", "\\\.git(\\|$)", "\\\.idea(\\|$)")

Get-ChildItem -Path $RootPath -Recurse -Force |
    Where-Object {
        $full = $_.FullName
        $isSkipped = $false
        foreach ($pattern in $SkipDirs) {
            if ($full -match $pattern) { $isSkipped = $true; break }
        }
        (-not $isSkipped) -and ($_.Name -match [regex]::Escape($SearchTerm))
    } |
    Sort-Object { $_.FullName.Length } -Descending |
    ForEach-Object {
        $NewName = $_.Name -ireplace [regex]::Escape($SearchTerm), $ReplaceTerm
        $DestPath = Join-Path -Path $_.Parent.FullName -ChildPath $NewName

        if ($_.FullName -eq $DestPath) { return }

        if (-not (Test-Path -LiteralPath $DestPath)) {
            Rename-Item -LiteralPath $_.FullName -NewName $NewName -Verbose
        }
        elseif ($_.PSIsContainer -and (Test-Path -LiteralPath $DestPath -PathType Container)) {
            Get-ChildItem -LiteralPath $_.FullName -Force | Move-Item -Destination $DestPath -Force -Verbose
            Remove-Item -LiteralPath $_.FullName -Force -Verbose
        }
        else {
            Write-Warning "Skipped '$($_.FullName)' because '$DestPath' already exists."
        }
    }