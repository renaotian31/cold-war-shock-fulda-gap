"""检查本地编译依赖；不下载、修改或上传任何文件。"""
import hashlib
from pathlib import Path


def main():
    root = Path(__file__).resolve().parent
    ok = True
    for row in (root / 'checksums.sha256').read_text(encoding='utf-8').splitlines():
        expected, name = row.split()
        path = root / name
        if not path.is_file():
            print('缺少：', name)
            ok = False
            continue
        digest = hashlib.sha256()
        with path.open('rb') as file:
            for chunk in iter(lambda: file.read(1024 * 1024), b''):
                digest.update(chunk)
        if digest.hexdigest() != expected:
            print('版本或内容与参考文件不同：', name)
            ok = False
        else:
            print('一致：', name)
    if not ok:
        print('请按 libs/README.md 核对版本和文件名。')
    return 0 if ok else 1


if __name__ == '__main__':
    raise SystemExit(main())
