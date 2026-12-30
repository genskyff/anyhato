param([switch] $RequireDeviceTests)

$ErrorActionPreference = 'Stop'
$report = Join-Path $env:RUNNER_TEMP 'test-summary.txt'
$counts = @{ unit = 0; device = 0 }
$failed = 0
$lines = [System.Collections.Generic.List[string]]::new()
$paths = @(
    'app/build/test-results/test*UnitTest/TEST-*.xml'
    'modules/*/build/test-results/test*UnitTest/TEST-*.xml'
    'app/build/outputs/androidTest-results/connected/debug/TEST-*.xml'
)
foreach ($file in Get-ChildItem -Path $paths -File -ErrorAction Ignore) {
    $kind = if ($file.FullName -match 'androidTest-results') { 'device' } else { 'unit' }
    $reader = [System.Xml.XmlReader]::Create($file.FullName)
    try {
        $xml = [xml]::new()
        $xml.Load($reader)
    } finally {
        $reader.Dispose()
    }
    $counts[$kind] += $xml.SelectNodes('//testcase[not(skipped)]').Count
    foreach ($case in $xml.SelectNodes('//testcase[failure or error]')) {
        $failed++
        $id = "$($case.classname).$($case.name)"
        if ($id -cmatch '^dev\.binwalker\.anyhato(\.[a-zA-Z_][a-zA-Z_0-9]*)+Test\.[a-zA-Z_][a-zA-Z_0-9]*$' -and $id -notmatch '\d{4}') {
            # Keep the test call site without exposing assertion messages or UI content
            $trace = $case.SelectSingleNode('failure|error').InnerText
            $location = if ($trace -cmatch "(?m)^\s*at $([regex]::Escape($id))\(\w+\.kt:([1-9][0-9]{0,3})\)\r?$") {
                " (line $($Matches[1]))"
            }
            $lines.Add("Failed $kind test: $id$location")
        }
    }
}
$lines.Add("Tests executed: unit=$($counts.unit) device=$($counts.device) failed=$failed")
$lines | Set-Content -LiteralPath $report -Encoding utf8NoBOM
$lines
if ($RequireDeviceTests -and $counts.device -lt 1) { throw 'No device tests ran.' }
if ($failed) { throw 'Test failures reported.' }
