param([int]$Port=18081,[int]$RedisPort=16379)
$ErrorActionPreference='Stop'
Set-Location (Split-Path $PSScriptRoot -Parent)
$env:REDIS_PORT=[string]$RedisPort
$env:SERVER_PORT=[string]$Port
$env:SPRING_PROFILES_ACTIVE='demo'
$jar='target/pet-care-platform-1.0.0.jar'
if(!(Test-Path $jar)){& (Join-Path $PSScriptRoot 'build.ps1') -SkipTests}
Write-Host "Start Redis locally on port $RedisPort before opening http://127.0.0.1:$Port/"
& java -jar $jar
exit $LASTEXITCODE