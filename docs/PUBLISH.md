# r301 开源发布指南：第一次把模组代码放到 GitHub

这份指南用 **GitHub Desktop** 演示，适合 Windows 和 macOS，不用输入 Git 命令。你会先建一个只有自己能看的仓库，检查后再决定是否公开。**仓库**就是在 GitHub 上存放项目文件和修改记录的地方。

这次发布的是 **Cold War Shock: Fulda Gap 的 r301 主模组代码快照**。有权按该许可发布的原创代码采用 [GNU GPL 第 3 版，仅此版本（GPL-3.0-only）](../LICENSE)。代码包不含游戏素材和第三方模组 JAR，不能直接编译或装进游戏。

## 1. 下载并解压

1. 在 AutoMods 右侧「资产」下载 `commandable_gunners-1.0.0-r301-code-only.zip`。如果你已经在解压后的文件夹里看到了这份指南，不用再下载。
2. Windows：右键 ZIP，选「全部解压缩」。macOS：双击 ZIP。
3. 打开解压后的 `commandable_gunners-1.0.0-r301-code-only` 文件夹。找到**直接**看到 `README.md` 和 `LICENSE` 的那一层。稍后要复制的是这一层**里面的文件**，不是 ZIP 或整个外层文件夹。

应该能看到这些内容：

```text
.gitignore             告诉 Git 哪些本地文件不要提交（可能被隐藏）
README.md              GitHub 仓库首页展示的项目说明
LICENSE                许可证全文
THIRD_PARTY.md         第三方内容与许可说明
build.gradle           原工程的构建配置
settings.gradle        构建工程设置
gradle.properties      构建参数
docs/                  这份发布指南
libs/                  依赖说明和本地校验文件，不含模组 JAR
scripts/               随源码提供的构建脚本
src/                   主模组源码和必要的配置、署名
```

## 2. 确认哪些内容有权公开

- 打开 `README.md` 和 [`THIRD_PARTY.md`](../THIRD_PARTY.md)。保留包内的完整 `LICENSE` 和版权、署名声明。`GPL-3.0-only` 不会给他人的代码、模型、贴图或音效改许可；不要另外选一份许可证覆盖所有文件。
- 如果你认出包内某段代码另有来源，先核对是否可以再分发、是否需要补署名。不确定就先不要提交或上传，私有仓库也不是上传许可。
- 不要往包里补原工程的素材、`mods` 文件夹、其他模组 JAR、日志、账号资料或授权聊天记录。`libs/` 只有说明和校验文件是正常的；不必把缺失的文件补上才能发布这份代码快照。

## 3. 安装 GitHub Desktop，登录 GitHub

1. 没有 GitHub 账号的话，先到 [GitHub](https://github.com/) 注册并验证邮箱。
2. 在电脑安装 [GitHub Desktop](https://desktop.github.com/)，打开后点 **Sign in to GitHub.com**。浏览器要求确认授权时，确认后回到桌面应用。

## 4. 新建一个空仓库

1. 在 GitHub Desktop 选 **File → New repository**。**Name** 填 `cold-war-shock-fulda-gap`，也可以用自己的项目名。**Local path** 选一个存放新仓库的父文件夹，例如「文档」。不要选原模组工程或已经有历史的仓库。
2. 不勾选 **Initialize this repository with a README**；**Git ignore** 和 **License** 都选 **None**。源码包里已经有这三份文件。
3. 点 **Create repository**。然后选 **Repository → Show in Explorer**（Windows）或 **Show in Finder**（macOS），打开刚创建的仓库文件夹。这时还没有把代码上传到网上。

## 5. 复制文件，保存第一份本地版本

1. 把第 1 步找到的那一层内容复制到刚打开的仓库文件夹，记得带上 `.gitignore`。Windows 找不到隐藏文件时可在资源管理器开启「显示隐藏的项目」；macOS 在 Finder 中按 `⌘ + Shift + .` 切换显示隐藏文件；有些系统默认就能看到它。
2. 检查新仓库里直接就能看到 `README.md`、`LICENSE` 和 `src/`。如果点进一个同名子文件夹才能看到它们，就把里面的文件移到仓库顶层。不动新仓库自己生成的隐藏 `.git` 文件夹。
3. 回到 GitHub Desktop 的 **Changes**（变更）页，检查列表：应该有源码、构建文件和说明，不应有 ZIP、JAR、游戏素材、日志或私人资料。如果列表为空，先核对文件是不是复制到了 GitHub Desktop 打开的那个仓库。
4. 左下 **Summary** 填 `导入 r301 主模组源码`，再点 **Commit to main**。这里的 **Commit** 是保存一次本地版本记录，还不是公开，也不是上传。

## 6. 先发布为私有仓库，再检查网页

1. 确认有权上传这些文件后，点 **Publish repository**，核对 **Owner** 是你的账号，并勾选 **Keep this code private**。再点弹窗里的 **Publish repository**。如果提示同名仓库已存在，可以在发布窗口换一个名字。
2. 点 **View on GitHub**，或在浏览器打开 `https://github.com/你的账号/仓库名`。确认仓库标记为 **Private**、首页显示项目的 `README.md`，并且能打开 `LICENSE`、`THIRD_PARTY.md` 和 `src/`。
3. 如果发现误传了本不该上传的文件，不要把这个仓库改公开。删掉首页可见文件不等于从旧版本移除它；最容易检查的做法是用确认干净的文件另建一个新仓库。

## 7. 检查无误后，改成公开

1. 在 GitHub 网页打开这个仓库，点 **Settings → General**。滚到页面底部的 **Danger Zone**，进入 **Change repository visibility**，选择 **Change to public**。
2. 阅读 GitHub 的提示并按对话框确认。公开后，其他人就能查看、下载代码及仓库历史；之后即使改回私有，也收不回别人已经保存的副本。
3. 看到 **Public** 后，开浏览器的无痕窗口，不登录也能看到仓库首页，就说明公开成功。分享仓库首页链接即可。别人可以从 **Code → Download ZIP** 下载公开的文件，不需要你另外上传一份 ZIP。

## 暂时不要发布游戏安装包

- 这份 ZIP 不是玩家安装包，也不能独立编译完整模组。GitHub 的 **Download ZIP** 或 **Source code (zip)** 都不会补齐省略的素材和依赖。
- r301 的构建会把《防御工事》的处理后代码和资源并进成品，它的原文件标注为 `All Rights Reserved`（保留所有权利）。这份 ZIP 不包含它的源码。**不要把当前整合版 JAR 上传到 GitHub Releases 或模组平台**，除非确认有权按这种方式合并和再分发、相关许可证相容，并能按适用条款向接收者提供包含该组件在内的完整对应源码。
- 将来要公开模型、贴图、动画、音效或改色版时，逐项核对作者、来源、许可及署名要求；没确认的素材先不要上传。

## GitHub 官方帮助

- [用 GitHub Desktop 创建第一个仓库](https://docs.github.com/zh/desktop/overview/creating-your-first-repository-using-github-desktop)
- [设置仓库可见性](https://docs.github.com/zh/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility)
