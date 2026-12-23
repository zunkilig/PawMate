param([switch]$SkipTests,[switch]$WithMcp)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$maven=Get-Command mvn.cmd -ErrorAction Stop
$argsList=@('-B','verify')
if($SkipTests){$argsList+='-DskipTests'}
& $maven.Source @argsList
if($LASTEXITCODE -ne 0){throw 'Build failed'}
if($WithMcp){& $maven.Source -B -f tools/pawmate-mcp/pom.xml package; if($LASTEXITCODE -ne 0){throw 'MCP build failed'}}