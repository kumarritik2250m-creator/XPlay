# Security notes

This lists what the current code does, including its limits.

## Private Vault

- A copy of the file is encrypted with AES-256-GCM using an Android Keystore key and stored in app-private storage.
- PINs are stored as salted PBKDF2-HMAC-SHA256 hashes (12,000 iterations).

**Limits**

- **The original file is not deleted.** XPlay hides it in its own Recycle Bin, so gallery and file manager apps can still see it until it is permanently deleted.
- Playback writes a decrypted temporary file to the app cache. It is cleared on lock or exit.
- `android:allowBackup` is on. The Keystore key is not backed up, so restored Vault files cannot be decrypted.
- Uninstalling the app loses everything in the Vault.

## Wi-Fi Drop

The server has **no password**. While it is running, anyone on the same network who opens the address can download the library's videos and audio and upload files. Traffic is plain HTTP. Use it only on a trusted network. It stops when you leave the screen.

## Network streaming

- Cleartext HTTP is allowed for stream links.
- Saved SMB passwords are stored unencrypted in the app's private database.
