param([int]$Port=18081,[int]$RedisPort=16379)
& (Join-Path $PSScriptRoot 'start-pawmate.ps1') -Port $Port -RedisPort $RedisPort