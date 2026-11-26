@echo off
REM Member 2 - generate the development TLS keystore for secure dispatch (port 9443).
REM Run from the backend folder: certs\generate-keystore.cmd
REM A keystore is already committed for convenience; use this only to regenerate it.

setlocal
set KEYSTORE=certs\rescuelink-tls.p12
set PASSWORD=changeit

keytool -genkeypair -alias rescuelink-tls -keyalg RSA -keysize 2048 -validity 3650 ^
  -storetype PKCS12 -keystore %KEYSTORE% -storepass %PASSWORD% ^
  -dname "CN=localhost, OU=RescueLink, O=RescueLink, L=Colombo, C=LK" ^
  -ext "SAN=dns:localhost,ip:127.0.0.1"

echo Created %KEYSTORE% (password: %PASSWORD%)
endlocal
