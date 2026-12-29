# KimchiProjectsCore

kimchi の Minecraft サーバー（Folia）向けコアプラグイン。
機能はすべて「モジュール」として実装し、`config.yml` で個別に ON/OFF できる。

## 構成

- 言語: Java 25
- 対象: Folia 26.2（Paper API 26.2 に対してコンパイル）
- ビルド: Gradle 9.9.4（Kotlin DSL）
- 追加ライブラリなし。Paper API はサーバー側が持っているので jar には含まれない

```
src/main/java/dev/kimchi64/kimchiprojects/
├── KimchiProjectsCorePlugin.java   # 入口。モジュールの登録と起動・停止
├── core/
│   ├── PluginModule.java           # モジュールの共通インターフェース
│   ├── ModuleManager.java          # モジュールの ON/OFF 管理
│   └── CoreCommand.java            # /kimchiprojects コマンド
└── modules/
    └── welcome/
        └── WelcomeModule.java      # 例: ログイン時の歓迎メッセージ
```

## ビルド

JDK 25 と Gradle 9.9.4 が必要。

```powershell
gradle build
```

成果物は `build/libs/KimchiProjectsCore-0.1.0.jar`。
これをサーバーの `plugins` フォルダに入れて再起動する。

GitHub Actions でも push のたびに同じビルドとテストが走る
（`.github/workflows/build.yml`）。

## コマンド

| コマンド | 内容 |
| --- | --- |
| `/kimchiprojects` | バージョンとモジュールの状態を表示 |
| `/kimchiprojects modules` | モジュール一覧と ON/OFF を表示 |
| `/kimchiprojects reload` | `config.yml` を読み直してモジュールを再起動 |

別名 `/kpc`。権限は `kimchiprojects.admin`（デフォルトは OP のみ）。

## 設定

初回起動で `plugins/KimchiProjectsCore/config.yml` が作られる。

```yaml
modules:
  welcome:
    enabled: true
    join-message: "<green>ようこそ、<player>！</green>"
```

`enabled: false` にするとそのモジュールだけ止まる。
文面は MiniMessage 形式で、`<player>` がプレイヤー名に置き換わる。

## モジュールの追加方法

1. `modules/<名前>/` パッケージを作り、`PluginModule` を実装する
   （`WelcomeModule` が雛形。イベントを聞くなら `Listener` も実装し、
   `onDisable()` で `HandlerList.unregisterAll(this)` すること）
2. `KimchiProjectsCorePlugin.onEnable()` に登録を1行足す
3. `config.yml` に `modules.<id>.enabled` を足す

## Folia での注意

このサーバーは Folia なので、昔の Bukkit の書き方は一部使えない。

- `Bukkit.getScheduler()`（BukkitScheduler）は使わない。
  代わりにリージョン／エンティティ／グローバルリージョン／非同期スケジューラを使う
- テレポートは `player.teleportAsync(...)` を使う
- 他のリージョンにあるブロックやエンティティを直接触らない

`paper-plugin.yml` の `folia-supported: true` は、Folia 対応を宣言するもので、
これがないと Folia ではプラグイン自体が読み込まれない。

## 資源ワールド（teleportモジュール）

FoliaではMultiverseが読み込まれず、起動中のワールド作成もできない。
そのため資源ワールドはデータパックのカスタムディメンション
`minecraft:shigen` として起動時に読み込ませる。

- `/shigen` … 資源ワールドのスポーンへ移動
- `/shigen nether` … 資源ネザー `minecraft:shigen_nether` へ移動
- `/shigen end` … 資源エンド `minecraft:shigen_end` へ移動
- `/spawn` … 通常ワールドの -48 65 16（config.ymlで変更可）へ移動

資源ワールド系ではゲートを使わず、コマンドで移動する。
全6ディメンションで死んでもアイテムを落とさない設定は
config.yml の `modules.teleport.keep-inventory` で切り替えできる。

導入手順:

1. `server-setup/shigen-datapack` フォルダを、メインワールドの
   `datapacks` フォルダへコピーする（名前は `shigen` など任意）
2. jarを `plugins` に入れてサーバーを再起動する
3. ログに `Resource world 'minecraft:shigen' found.` と出れば成功

週1回リセットは config.yml の `modules.teleport.reset` で設定できる
（曜日・時刻・警告タイミング・動作）。Foliaでは起動中にワールドを
消せないため、リセット時刻にプレイヤーをスポーンへ戻し、フラグファイルを
書いてサーバーを止める。Dockerの `restart: unless-stopped` で再起動し、
itzgイメージの `PRE_START_SCRIPT` に `server-setup/shigen-reset.sh` を
指定しておくと、起動前に資源ワールド系3つのフォルダが削除され、
シードもランダムに書き換えられて新しいワールドが生成される。
手動リセットも同じフォルダ削除＋再起動。

制限も config.yml の `modules.teleport.restrictions` で設定できる
（ワールドボーダー半径、PvP可否）。

今後の予定: `/home`（登録したワールド＋座標へ帰る）と
`/xtp`（今いるワールドの中で座標指定ワープ）。

## 毎日再起動

config.yml の `modules.teleport.restart` で設定できる。初期値は毎日04:00、
警告は30・10・5・3・2・1分前と30秒前、10秒前からカウントダウン。
プラグインがサーバーを止め、Dockerの `restart: unless-stopped` が
コンテナを起こす。週1回リセットの日は、再起動に合わせてリセットも行う。
