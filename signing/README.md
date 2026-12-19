# Release signing key

`release.jks.enc` is the app's permanent signing key, encrypted with AES-256 (openssl, PBKDF2).
CI decrypts it with the `SIGNING_PASSWORD` repository secret, which is also the keystore and key password.

Keep `SIGNING_PASSWORD` somewhere safe (e.g. a password manager). If it is lost, future builds can't be
signed with this key, and installed copies would have to be uninstalled before updating.

Certificate SHA-256: 48:FC:AE:E3:C4:99:4D:9D:53:EE:15:07:5F:16:07:84:65:44:DF:05:7F:A7:05:D9:C6:DA:18:B3:6E:69:DC:51
