$ErrorActionPreference='Stop'
$projectRoot=Split-Path $PSScriptRoot -Parent
$mcpJar=Join-Path $projectRoot 'tools\pawmate-mcp\target\pawmate-mcp-1.0.0.jar'
if(!(Test-Path -LiteralPath $mcpJar)){throw '请先运行 scripts/build.ps1 -SkipTests -WithMcp'}
if(!$env:PAWMATE_TOKEN){throw '请先设置 PAWMATE_TOKEN 为本人的演示登录令牌'}
& java -jar $mcpJar
exit $LASTEXITCODE
