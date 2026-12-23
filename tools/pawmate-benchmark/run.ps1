param(
    [int]$HttpPort = 28081,
    [int]$RedisPort = 26379,
    [int]$MySqlPort = 23306,
    [ValidateSet('measure', 'consistency')]
    [string]$Suite = 'measure',
    [string]$JavaHome = $env:JAVA_HOME,
    [string]$MySqlBin = $env:MYSQL_BIN,
    [string]$RedisServer = $env:REDIS_SERVER_EXE,
    [string]$WorkRoot = $env:TEMP
)

$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$jarPath = Join-Path $projectRoot 'target/pet-care-platform-1.0.0.jar'
if (!(Test-Path -LiteralPath $jarPath)) { throw "Build the application JAR first: $jarPath" }
$runName = 'pawmate-benchmark-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + $PID
$runDir = (New-Item -ItemType Directory -Path (Join-Path $WorkRoot $runName)).FullName.Replace('\', '/')
$mysqlDir = (New-Item -ItemType Directory -Path (Join-Path $runDir 'mysql')).FullName.Replace('\', '/')
$redisDir = (New-Item -ItemType Directory -Path (Join-Path $runDir 'redis')).FullName.Replace('\', '/')
$children = [System.Collections.Generic.List[System.Diagnostics.Process]]::new()

function Test-LocalPort([int]$Port) {
    $client = [Net.Sockets.TcpClient]::new()
    try { $client.Connect('127.0.0.1', $Port); return $true }
    catch { return $false }
    finally { $client.Dispose() }
}

function Start-BenchmarkProcess([string]$Executable, [string[]]$ProcessArguments, [string]$ProcessName) {
    $launchParameters = @{
        FilePath = $Executable
        ArgumentList = $ProcessArguments
        WorkingDirectory = $runDir
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = Join-Path $runDir "$ProcessName.out.log"
        RedirectStandardError = Join-Path $runDir "$ProcessName.err.log"
    }
    $child = Start-Process @launchParameters
    $children.Add($child)
    return $child
}

function Wait-LocalService([int]$Port, [System.Diagnostics.Process]$Process) {
    foreach ($attempt in 1..120) {
        if ($Process.HasExited) { throw "Service on port $Port exited. See $runDir" }
        if (Test-LocalPort $Port) { return }
        Start-Sleep -Milliseconds 250
    }
    throw "Service did not open port $Port. See $runDir"
}

$ports = @($HttpPort, $RedisPort, $MySqlPort)
if (@($ports | Select-Object -Unique).Count -ne 3) { throw 'Provide three distinct ports' }
foreach ($port in $ports) {
    if ($port -lt 1024 -or $port -gt 65535 -or (Test-LocalPort $port)) {
        throw "Benchmark requires a free, unprivileged loopback port: $port"
    }
}

Write-Output "Run directory: $runDir"
Push-Location -LiteralPath $runDir
try {
    $java = Join-Path $JavaHome 'bin/java.exe'
    $mysql = Join-Path $MySqlBin 'mysql.exe'
    $mysqld = Join-Path $MySqlBin 'mysqld.exe'
    & (Join-Path $JavaHome 'bin/jar.exe') xf $jarPath
    if ($LASTEXITCODE -ne 0) { throw 'JAR extraction failed' }
    $cp = 'BOOT-INF/classes;BOOT-INF/lib/*'
    & (Join-Path $JavaHome 'bin/javac.exe') -parameters -encoding UTF-8 -cp $cp -d . (Join-Path $PSScriptRoot 'BenchmarkApplication.java')
    if ($LASTEXITCODE -ne 0) { throw 'Benchmark compilation failed' }

    $dataArg = '"--datadir={0}"' -f $mysqlDir
    $mysqlInit = Start-BenchmarkProcess $mysqld @('--no-defaults', '--initialize-insecure', $dataArg) 'mysql-init'
    if (!$mysqlInit.WaitForExit(30000) -or $mysqlInit.ExitCode -ne 0) { throw "MySQL initialization failed. See $runDir" }
    $mysqlServer = Start-BenchmarkProcess $mysqld @(
        '--no-defaults','--bind-address=127.0.0.1',"--port=$MySqlPort",$dataArg,
        '--mysqlx=OFF','--skip-log-bin',('"--log-error={0}/mysql-server.log"' -f $runDir)
    ) 'mysql'
    Wait-LocalService $MySqlPort $mysqlServer
    $sql = 'CREATE DATABASE pawmate_benchmark CHARACTER SET utf8mb4;'
    & $mysql --no-defaults --host=127.0.0.1 "--port=$MySqlPort" --user=root --protocol=TCP --execute $sql
    if ($LASTEXITCODE -ne 0) { throw 'Benchmark database creation failed' }
    $redis = Start-BenchmarkProcess $RedisServer @(
        '--bind','127.0.0.1','--port',"$RedisPort",'--appendonly','yes','--dir',('"{0}"' -f $redisDir)
    ) 'redis'
    Wait-LocalService $RedisPort $redis
    $dbUrl = "jdbc:mysql://127.0.0.1:${MySqlPort}/pawmate_benchmark?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
    $appArgs = @(
        '-Xms512m','-Xmx512m','-Duser.timezone=Asia/Shanghai','-cp',('".;{0}"' -f $cp),'benchmark.BenchmarkApplication',
        '--server.address=127.0.0.1',"--server.port=$HttpPort",'--spring.profiles.active=demo,mysql',
        '--spring.config.additional-location=','--spring.redis.host=127.0.0.1',"--spring.redis.port=$RedisPort",
        '--spring.redis.password=','--spring.redis.database=0',"--spring.datasource.url=$dbUrl",
        '--spring.datasource.username=root','--spring.datasource.password=',
        '--spring.sql.init.mode=always','--spring.sql.init.schema-locations=classpath:db/petcare-schema.sql',
        '--paw.cache.local=false','--paw.cache.bloom=false','--petcare.worker-enabled=true'
    )
    $backend = Start-BenchmarkProcess $java $appArgs 'backend'
    Wait-LocalService $HttpPort $backend
    $appLog = Join-Path $runDir 'backend.out.log'
    $ready = $false
    foreach ($attempt in 1..120) {
        if ($backend.HasExited) { throw "Application exited. See $runDir" }
        if (Select-String -LiteralPath $appLog -Pattern 'PawMate benchmark ready' -Quiet) { $ready = $true; break }
        Start-Sleep -Milliseconds 250
    }
    if (!$ready) { throw "Application startup did not finish. See $runDir" }

    $node = (Get-Command node.exe -ErrorAction Stop).Source
    & $node (Join-Path $PSScriptRoot ($Suite + '.cjs')) $HttpPort (Join-Path $runDir 'results.json')
    if ($LASTEXITCODE -ne 0) { throw "Benchmark assertions failed. See $runDir" }
    Write-Output "Results: $runDir/results.json"
} finally {
    foreach ($child in @($children | Sort-Object StartTime -Descending)) {
        if (!$child.HasExited) {
            Stop-Process -InputObject $child
            $child.WaitForExit(5000) | Out-Null
        }
    }
    Pop-Location
}
