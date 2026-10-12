[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location $repositoryRoot

$findings = @()
$candidateFiles = @(
    git ls-files --cached --others --exclude-standard |
        Sort-Object -Unique
)

$sensitiveFilePatterns = @(
    '(?i)(^|/)\.env($|\.)',
    '(?i)\.(pem|key|p12|pfx|jks|keystore)$',
    '(?i)\.(dump|bak|sql\.gz)$',
    '(?i)(^|/)(backups?|secrets?|uploads?)/',
    '(?i)(^|/)project\.private\.config\.json$'
)

foreach ($file in $candidateFiles) {
    if (-not $file -or $file -eq '.env.example') {
        continue
    }

    foreach ($pattern in $sensitiveFilePatterns) {
        if ($file -match $pattern) {
            $findings += "tracked-sensitive-file|$file|0"
            break
        }
    }
}

$contentRules = @(
    'private-key-header|-----BEGIN (RSA |EC |OPENSSH |DSA )?PRIVATE KEY-----',
    'credentialed-jdbc-url|jdbc:mysql://[^ ]+:[^@ ]+@',
    'github-token|gh[pousr]_[A-Za-z0-9]{20,}',
    'aws-access-key|AKIA[0-9A-Z]{16}',
    'tencent-access-key|AKID[A-Za-z0-9]{13,}'
)

foreach ($definition in $contentRules) {
    $parts = $definition.Split('|', 2)
    $ruleName = $parts[0]
    $pattern = $parts[1]

    foreach ($file in $candidateFiles) {
        if ($file -eq '.env.example' -or
            $file -eq 'scripts/check-secrets.ps1' -or
            -not (Test-Path -LiteralPath $file -PathType Leaf)) {
            continue
        }

        # Scan text sources only; do not decode binary image assets as text.
        if ([IO.Path]::GetExtension($file) -notin @(
            '.java', '.js', '.cjs', '.mjs', '.json', '.yaml', '.yml', '.xml',
            '.properties', '.md', '.ps1', '.sql', '.txt', '.wxml', '.wxss', '.env'
        )) {
            continue
        }

        $lineNumber = 0
        foreach ($line in Get-Content -LiteralPath $file -Encoding UTF8 -ErrorAction SilentlyContinue) {
            $lineNumber++
            if ($line -match $pattern) {
                $findings += "$ruleName|$file|$lineNumber"
            }
        }
    }
}

if ($findings.Count -gt 0) {
    Write-Host 'Secret scan failed. Match values are hidden.' -ForegroundColor Red
    foreach ($finding in ($findings | Sort-Object -Unique)) {
        $parts = $finding.Split('|', 3)
        Write-Host ("rule={0} file={1} line={2}" -f $parts[0], $parts[1], $parts[2])
    }
    exit 1
}

Write-Host ("Secret scan passed: checked {0} tracked or unignored files." -f $candidateFiles.Count) -ForegroundColor Green
exit 0
