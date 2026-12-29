# Bookmark Pocket 1.0.0

pixivのブックマークをスマホに保存。

[![Android版をダウンロード](download-android.svg)](https://github.com/Take-No-Break/BookmarkPocket/releases/download/v1.0.0/BookmarkPocket-1.0.0.apk)
[![Windows版をダウンロード](download-windows.svg)](https://github.com/Take-No-Break/BookmarkPocket/releases/download/v1.0.0/BookmarkPocket-1.0.0-Windows-x64.zip)

[English](README.md) · [ダウンロード一覧](https://github.com/Take-No-Break/BookmarkPocket/releases/latest)

**Android 10以降**　APKを開いてインストールします。<br>
**Windows 10 / 11（64ビット）**　ZIPをすべて展開して `BookmarkPocket.exe` を開きます。.NET Framework 4.8 と [WebView2](https://developer.microsoft.com/microsoft-edge/webview2/) が必要です。Windows版は未署名で、Windows実機での動作は未確認です。

pixivにログインし、数字のユーザーIDと保存先を確認して「原寸で保存」を押します。まずは3作品でお試しください。

### 更新とバックグラウンド保存

保存が終わってから更新してください。Androidは旧版を削除せずに新しいAPKを開きます。「バックグラウンドで保存」をオンにして通知を許可すると、画面ロック中も保存を続けられます。停止は通知からできます。Windowsは新しいフォルダに展開してショートカットを更新してください。保存中は最小化できます。

TXTは1作品につき1ファイルです。同じ作品IDとページ番号の画像は保存済みとみなし、上書きしません。

### プライバシー

非公式アプリです。非公開の作品も端末に暗号化せず保存するため、保存先の共有設定にご注意ください。保存が許可された作品に限ってご利用ください。ログインとダウンロードにはインターネット接続が必要です。

### 開発者向け

GPTで制作した、端末上で動くシンプルなアプリです。[ビルド手順とクレジット](BUILD.md)
