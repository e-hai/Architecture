# P1 封版与批次 Tag 清理台账（2026-12-08）

> 本次提交发生在 P1 封版之后，仅属文档台账整理，不改变 `drama-p1` 的指向，也不修改任何源码。

---

## 一、P1 封版点与当前保留 Tag

P1 阶段所有验收项及 `./kmp check --full`（`291/291` 通过，退出码 `0`）完成后，已在 `app/drama` 封版提交 `95395137bbc4fcecaebe3d7fda179a99147b053e` 上创建附注标签 `drama-p1`，并清理 P1 过程中的 5 个批次 tag。

当前本地与远端 `origin` 仅保留以下 2 个基线 tag：

| Tag 名称 | 类型 | Tag 对象 ID | Peel Commit | 用途说明 |
| :--- | :--- | :--- | :--- | :--- |
| `drama-p0` | annotated | `89ba7193a7279d752f153a2fd4a9fee7992aaaff` | `047cf811800c87fd4c8ce9dff30eed613fc60220` | P0 阶段封版基线 |
| `drama-p1` | annotated | `90bebaabc0462336e38b942f490c2afbc01562c5` | `95395137bbc4fcecaebe3d7fda179a99147b053e` | P1 阶段封版基线（当前有效基线） |

---

## 二、已删除的 P1 批次 Tag 清单

以下 5 个过程批次 tag 已于 **2026-12-08** 在本地仓库与远端 `origin` 同步删除：

| Tag 名称 | 原 Tag 对象 ID | 原 Peel Commit | 删除日期 | 对应批次范围 |
| :--- | :--- | :--- | :--- | :--- |
| `drama-p1a` | `91b7075a6f45054d7368893147498f067b20038d` | `5af1b243759b3f1bcf07f713c85e232a89912f8c` | `2026-12-08` | P1 第一批收口基线 |
| `drama-p1b` | `a211686c2436d8a6b9330913baf58c685f798d6a` | `18551a094bf6136a86dfbad91f21c7a7fc1af482` | `2026-12-08` | D-19 剧集详情页 |
| `drama-p1c` | `bdee8471b4a86635d62a94691ec4b8f8fe81cf02` | `f29032df2e98a37fcb24661e604dba56bd6ff621` | `2026-12-08` | 剧场多题材分类、独立搜索、热播榜与飙升榜 |
| `drama-p1d` | `8a52fc075491fb0c7f3a5388922e7c5761e30b88` | `6df2c07a59ec294a04e584889016083fe3a011f8` | `2026-12-08` | D-14 评论真列表 |
| `drama-p1e` | `b898fc51fbaacf1b0888e59b20124edcc650acc4` | `95395137bbc4fcecaebe3d7fda179a99147b053e` | `2026-12-08` | 系统剪贴板/系统分享与本地青少年模式（含补正） |

---

## 三、删除原因

1. 批次 tag（`drama-p1a` ~ `drama-p1e`）属于 P1 开发期间分批验收的过程产物，其所覆盖的全部提交与功能已由最终封版点 `drama-p1`（`9539513`）完整收拢。
2. 若在仓库中长期保留过程批次 tag，后续接手或回溯排查时容易引发「`drama-p1` 与 `drama-p1e` 等哪个才是当前有效基线」的歧义，因此封版后统一收归至 `drama-p0` 与 `drama-p1`。

---

## 四、已删批次 Tag 恢复方法

若日后出于历史二分排查或单批追溯需要恢复任意已删批次 tag，按以下步骤从原 **Peel Commit** 与 **Tag 对象 ID** 对照重建即可：

1. **用原 Peel Commit 重建本地 annotated tag**（例：恢复 `drama-p1b`）：

   ```bash
   git tag -a drama-p1b 18551a094bf6136a86dfbad91f21c7a7fc1af482 -m "restore drama-p1b (original tag oid: a211686c2436d8a6b9330913baf58c685f798d6a)"
   ```

   > 若仍可从本地 git reflog / 历史对象库（`git cat-file -p <原 Tag 对象 ID>`）读到原始 tag 对象且尚未被 GC，也可先查回原始 tag 注解内容，或直接以 `git update-ref refs/tags/<tag> <原 Tag 对象 ID>` 精确恢复原 tag 对象本身。

2. **推送至远端（如有远端恢复需要）**：

   ```bash
   git push origin refs/tags/drama-p1b
   ```

3. **必须核对 Peel Commit 与原记录完全一致**：

   ```bash
   git rev-parse 'drama-p1b^{commit}'
   # 必须等于上表记录的 Peel Commit：18551a094bf6136a86dfbad91f21c7a7fc1af482
   ```
