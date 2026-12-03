# TLS keystore (Member 2 - secure dispatch)

`rescuelink-tls.p12` is a **self-signed development keystore** used by the TLS
assignment server on port 9443 (`com.rescuelink.tls`). It is a development key,
**not** a production certificate.

> **Generate it once before your first run.** Keys are kept out of version
> control (`.gitignore` ignores `certs/*.p12`), so this file is not in the repo.
> Run the generate script below from the `backend` folder. If the keystore is
> missing the app still boots - secure delivery is simply disabled and logged.

| Setting | Value |
| ------- | ----- |
| File | `rescuelink-tls.p12` (PKCS12) |
| Alias | `rescuelink-tls` |
| Password | `changeit` |
| CN / SAN | `localhost`, `127.0.0.1` |

## Configuration

`TlsProperties` reads `rescuelink.tls.keystore-path` and
`rescuelink.tls.keystore-password`. When those are blank (the default, since the
`TLS_KEYSTORE_*` env vars are empty), it falls back to this file and `changeit`.
To use your own keystore instead, set in `backend/.env`:

```properties
TLS_KEYSTORE_PATH=certs/your-keystore.p12
TLS_KEYSTORE_PASSWORD=your-password
```

## Generate / regenerate

From the `backend` folder:

```bash
# macOS / Linux
./certs/generate-keystore.sh

# Windows
certs\generate-keystore.cmd
```

The simulator (Member 3) connects as a TLS client. Because the certificate is
self-signed, the simulator must trust this keystore's certificate (or trust all
certs in the demo client).
