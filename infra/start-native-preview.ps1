# Convenience for this workstation's already provisioned verification tools.
# Standard portable project startup remains Docker Compose; see README.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $projectRoot
$jdkDirectory = Get-ChildItem .tools/java -Directory | Select-Object -First 1
if (-not $jdkDirectory -or -not (Test-Path backend/target/linklens-1.0.0.jar)) {
  throw 'Native verification tools or packaged JAR missing. Use the README build instructions.'
}
& "$($jdkDirectory.FullName)/bin/java.exe" -jar backend/target/linklens-1.0.0.jar --server.address=127.0.0.1 --spring.datasource.url=jdbc:postgresql://localhost:55432/linklens --spring.data.redis.port=56379
