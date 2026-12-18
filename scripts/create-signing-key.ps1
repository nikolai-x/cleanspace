# Creates the permanent CleanSpace signing key and stores it as GitHub repository secrets.
# Run it once, yourself. Keep the key file and its password: without them, updates cannot be installed
# over the app and it has to be uninstalled first.
param(
    [string]$Folder = (Join-Path $HOME 'CleanSpace-signing'),
    [securestring]$Password,
    [switch]$SkipUpload
)
$ErrorActionPreference = 'Stop'
$OutputEncoding = [System.Text.Encoding]::ASCII
$alias = 'cleanspace'
$keyFile = Join-Path $Folder 'cleanspace-release.p12'
$repo = Split-Path $PSScriptRoot -Parent

$openssl = (Get-Command openssl -ErrorAction SilentlyContinue).Source
if (-not $openssl) { $openssl = Join-Path $env:ProgramFiles 'Git\usr\bin\openssl.exe' }
if (-not (Test-Path $openssl)) { throw 'OpenSSL was not found. It is part of Git for Windows.' }
if (Test-Path $keyFile) { throw "A key already exists at $keyFile. Nothing was changed." }

if (-not $SkipUpload) {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'The GitHub CLI (gh) was not found.' }
    Push-Location $repo
    try { $existing = & gh secret list; if ($LASTEXITCODE -ne 0) { throw 'Could not read the GitHub secrets. Run: gh auth login' } }
    finally { Pop-Location }
    if ($existing -match 'KEYSTORE_BASE64') { throw 'GitHub already has a signing key. Nothing was changed.' }
}

function ConvertTo-PlainText([securestring]$Secret) {
    (New-Object System.Net.NetworkCredential('', $Secret)).Password
}
if (-not $Password) {
    $Password = Read-Host 'Choose a key password (12 or more letters and digits)' -AsSecureString
    $again = Read-Host 'Repeat the password' -AsSecureString
    if ((ConvertTo-PlainText $Password) -cne (ConvertTo-PlainText $again)) { throw 'The passwords do not match.' }
}
$plain = ConvertTo-PlainText $Password
if ($plain -cnotmatch '^[A-Za-z0-9]{12,}$') { throw 'Use at least 12 characters, only A-Z, a-z and 0-9.' }

New-Item -ItemType Directory -Force $Folder | Out-Null
$privateKey = Join-Path $Folder 'temp-key.pem'
$certificate = Join-Path $Folder 'temp-cert.pem'
$config = Join-Path $Folder 'temp-openssl.cnf'
try {
    # The password goes through the environment so it never appears in a command line.
    $env:CLEANSPACE_KEY_PASSWORD = $plain
    "[req]`ndistinguished_name=dn`nprompt=no`n[dn]`nCN=CleanSpace" | Out-File $config -Encoding ascii
    & $openssl req -x509 -newkey rsa:4096 -sha256 -days 10950 -config $config -keyout $privateKey -out $certificate -passout env:CLEANSPACE_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'Could not create the key.' }
    & $openssl pkcs12 -export -name $alias -inkey $privateKey -in $certificate -out $keyFile -passin env:CLEANSPACE_KEY_PASSWORD -passout env:CLEANSPACE_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'Could not save the key file.' }

    if (-not $SkipUpload) {
        $secrets = [ordered]@{
            KEYSTORE_PASSWORD = $plain
            KEY_ALIAS         = $alias
            KEY_PASSWORD      = $plain
            # Last, because the build only uses the key once this one exists.
            KEYSTORE_BASE64   = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keyFile))
        }
        Push-Location $repo
        try {
            foreach ($name in $secrets.Keys) {
                $secrets[$name] | & gh secret set $name
                if ($LASTEXITCODE -ne 0) { throw "Could not save $name on GitHub. The key file is at $keyFile." }
            }
        } finally { Pop-Location }
    }
} finally {
    Remove-Item Env:CLEANSPACE_KEY_PASSWORD -ErrorAction SilentlyContinue
    foreach ($file in $privateKey, $certificate, $config) { if (Test-Path $file) { Remove-Item $file -Force } }
}
Write-Host "Done. Back up this file and its password somewhere safe: $keyFile"
