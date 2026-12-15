# compiles matchbook and starts the search tool in one go
javac -d out (Get-ChildItem src\*.java).FullName
# only start it if the compile worked
if ($LASTEXITCODE -eq 0) { java -cp out Cli }