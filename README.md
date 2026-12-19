# Urtex Sklad — Android ilova

https://urtex.web.app saytini ochadigan Android ilova (WebView).

- Excel va JSON yuklab olishlar telefonning **Download** papkasiga saqlanadi
- Chop etish (print) Android'ning chop etish oynasi orqali ishlaydi
- Telefon raqamlari bosilganda qo'ng'iroq oynasi ochiladi

## APK qanday olinadi

`main` ga har bir push'dan keyin GitHub Actions APK'ni yig'adi:

- **Releases** bo'limida: `urtex-sklad.apk` (eng so'nggisi — "Latest")
- yoki **Actions** → oxirgi ishga tushirish → `urtex-sklad-apk`

Qo'lda ishga tushirish: Actions → "APK yig'ish" → **Run workflow**.

## Imzo kaliti

Yangi versiya eskisining ustidan o'rnatilishi uchun APK har safar bir xil kalit bilan
imzolanishi kerak. Kalit repoga qo'shilmaydi, u GitHub Secrets'da turadi:

- `KEYSTORE_B64` — `release.jks` faylining base64 ko'rinishi
- `KEYSTORE_PASS` — kalit paroli (alias: `urtex`)

Secrets bo'lmasa, APK vaqtinchalik debug kalit bilan imzolanadi.
