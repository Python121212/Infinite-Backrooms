# Infinite-Backrooms

Android向けバックルームゲームのプロジェクトです。

## アプリ構成

| 名前 | 内容 | 現在の状態 |
|---|---|---|
| `app1` | マップ作り専用アプリ | エディタ試作版（下記） |
| `app2` | ゲーム本体 | 真っ白な画面のみ |

app1 は「どんな感じにするか」を実物から考えるための試作版で、
起動直後からマイクラのようにブロックを積んでいく **3Dビルダー**
（ドラッグで視点、ボタン長押しで飛行移動、狙った場所にPlace／Break）
になっています。置けるブロックは床・壁・柱・ライト・出口・鍵・
アーモンドウォーター・スポーンと、エンティティ
（スマイラー／バクテリア／ハウンド）の出現ブロックで、
テーマはLv0 黄色い部屋／Lv1 暗い駐車場風／Lv2 配管の廊下風です。

3Dで建てたワールドは保存／読み込み／JSON書き出し／読み込みができ、
見下ろし視点のプレビュー（サニティ減少、アーモンド回復、鍵→出口、
追跡するエンティティ）でも遊べます。従来の2Dエディタも
「2D Edit」ボタンから開けます（3Dワールドを平面マップに変換して表示）。
マップ自体は自動生成せず、app1で手作りしたデータを app2 が読む想定です。

## APKの生成（GitHub CLI + GitHub Actions）

APK はローカルではなく GitHub Actions でビルドします。

```bash
# ワークフローを実行（gh = GitHub CLI）
gh workflow run build-apk.yml --ref arena/4439109b-infinite-backrooms

# 実行状況を見る
gh run list --workflow build-apk.yml
gh run watch <run-id>

# 完成したAPKをダウンロード
gh run download <run-id> --name app1-apk -D dist/app1
gh run download <run-id> --name app2-apk -D dist/app2
```

さらに、ワークフローがビルドしたAPKを `apk/` にコミットして戻すので、
`git pull` でもAPKを取得できます（例: `apk/app1-app1-debug.apk`）。

## APKをリリース（Releases）に設置する

APKはGitHub Releasesにも設置できます。専用ワークフロー
（`.github/workflows/release-apk.yml`）が `apk/` の最新APKを
リリース資産としてアップロードします。

```bash
gh workflow run release-apk.yml --ref arena/4439109b-infinite-backrooms -f tag_name=v0.1.0
gh run watch <run-id>
gh release view v0.1.0
```

`main` への push、またはこのワークフローのブランチへの push でも自動で実行されます。

## リリース署名（OpenSSL・鍵は固定）

- リリース署名の鍵は **OpenSSL で一度だけ生成した固定鍵（PKCS#12）** を使います。
- 鍵そのものは Git にコミットしません（公開リポジトリのため）。
- GitHub Actions では、リポジトリの Secrets から鍵を読み込んで署名します:
  - `RELEASE_KEYSTORE_BASE64` … OpenSSL で作った PKCS#12 鍵を Base64 化したもの
  - `RELEASE_KEYSTORE_PASSWORD` … 鍵ストアのパスワード
  - `RELEASE_KEY_ALIAS` … 鍵のエイリアス（例: `release`）
  - `RELEASE_KEY_PASSWORD` … 鍵のパスワード

鍵の新規作成（ローカルで一度だけ行う場合の例）:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out release-key.pem
openssl req -new -x509 -key release-key.pem -days 36500 \
  -subj "/CN=Infinite Backrooms Release/O=Python121212/C=JP" -out release-cert.pem
openssl pkcs12 -export -legacy -inkey release-key.pem -in release-cert.pem \
  -name release -passout pass:<password> -out release.p12
base64 release.p12   # 出力を RELEASE_KEYSTORE_BASE64 シークレットに登録する
```

> ⚠️ 固定鍵はアプリの署名そのものです。`release.p12` とパスワードは
> 外部に渡したり Git に上げたりせず、安全な場所にバックアップしてください。
> 鍵を紛失して作り直すと、既存インストールへの上書き更新ができなくなります。

Secrets が未登録の間は、ワークフローはインストール可能なデバッグ署名APKを
生成します。Secrets を登録して再実行すると、同じ固定鍵で署名された
リリースAPKが生成されます。

## 技術スタック（予定含む）

- Kotlin（Android ネイティブ）
- app2: 一人称3D（OpenGL ES予定）
- app1: マップを自動生成せず、専用アプリで作ったマップを app2 が読み込む構成（予定）
