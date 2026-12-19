@echo off
setlocal
pushd "%~dp0" || exit /b 1
if not exist target\classes mkdir target\classes
javac --release 21 -encoding UTF-8 -cp "lib/*" -d target\classes src\main\java\explorer\*.java
if errorlevel 1 goto erro
java -cp "target/classes;lib/*" explorer.BankDataExplorer
if errorlevel 1 goto erro
popd
exit /b 0
:erro
echo Verifique o JDK 21, as bibliotecas e a pasta dados.
popd
exit /b 1
