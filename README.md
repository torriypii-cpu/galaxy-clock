# Galaxy Clock (Android)

Galaxy純正時計の画面を参考にした、アラーム＋タイマーの試作アプリやで。

## できること
- 曜日指定・一度だけのアラーム、ラベル、オン／オフ
- アラームごとに端末内の音声ファイル（`audio/*`）を選択
- タイマー、プリセット、タイマー音声ファイルの選択
- 時刻になったら通知／鳴動画面を表示
- GitHub ActionsでDebug APKを自動ビルド

## GitHubでAPKを作る手順
1. このZIPを展開する。
2. 展開した中身をGitHubの新しいリポジトリへアップロードする（`.github/workflows/build-apk.yml` も含める）。
3. `Actions` タブでワークフローを有効にして、`Build APK` を実行する。`main` または `master` へのpushでも自動実行される。
4. 成功した実行を開き、下の `Artifacts` にある `galaxy-clock-debug-apk` をダウンロードする。
5. ZIPを解凍して `app-debug.apk` をAndroid端末に入れる。

## 注意
- Android 12以降は、正確なアラームの許可を端末設定で求められる場合があるで。アプリ内の案内から許可してな。
- Android 13以降は通知の許可も必要やで。
- 音声ファイルはAndroidのファイル選択画面から選ぶ。ファイル提供元が後で削除・移動した場合は、もう一度選び直してな。
- これはDebug APKの試作版やで。ストア配布向けの署名済みReleaseビルドや、機種ごとのバックグラウンド制限の検証は別途必要や。
- アラーム鳴動画面は通知の全画面表示が許可されない端末では、通知をタップして開く方式になる場合があるで。

## 技術メモ
- Kotlin + Jetpack Compose
- JDK 17 / Gradle 8.7 / Android Gradle Plugin 8.5.2
- GitHub Actionsのビルド成果物: `app/build/outputs/apk/debug/app-debug.apk`
