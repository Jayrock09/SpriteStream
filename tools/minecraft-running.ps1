# 0 = game running, 3 = idle, any other status = unable to confirm.
$ErrorActionPreference = 'Stop'
foreach ($process in Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='javaw.exe'") {
	if ([string]::IsNullOrWhiteSpace($process.CommandLine)) {
		throw "Cannot identify Java process $($process.ProcessId)"
	}
	if ($process.CommandLine -match 'PrismLauncher|KnotClient|devlaunchinjector|net\.minecraft\.client\.main\.Main|net\.neoforged\.devlaunch|--launchTarget[ =]+(forge|neo)?client') {
		Write-Output "running: pid $($process.ProcessId)"
		exit 0
	}
}
exit 3
