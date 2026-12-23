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
