"""Xuất minh chứng sử dụng AI (Claude Code) từ log phiên trên máy hiện tại.

Đọc ~/.claude/projects/<thư mục ứng với repo>/*.jsonl (bỏ subagents), chỉ giữ dòng do người dùng gõ,
ghi ra file văn bản theo từng phiên: thời gian (GMT+7), model, số commit trong khoảng phiên, prompt nguyên văn.
Email thật được che, prompt dài hơn 600 ký tự bị cắt và thêm "...".

Chạy:  python -I script/tests/export-ai-prompts.py <file-ra.txt> [nhãn-máy]
"""
import glob
import json
import os
import re
import subprocess
import sys
from datetime import datetime, timedelta, timezone

TZ = timezone(timedelta(hours=7))
MAX_LEN = 600
EMAIL = re.compile(r'[\w.+-]+@(?!example\.test\b|javachat\.local\b)[\w-]+(?:\.[\w-]+)+')
SECRET = re.compile(r'(?i)(password|passwd|api[_.-]?key|secret|kek)\s*[=:]\s*\S+|AIza[\w-]{20,}|sk-[\w-]{20,}')


def project_dir(repo):
    slug = re.sub(r'[^A-Za-z0-9]', '-', os.path.abspath(repo))
    return os.path.join(os.path.expanduser('~'), '.claude', 'projects', slug)


def user_text(o):
    if o.get('type') != 'user' or o.get('isMeta') or o.get('isSidechain'):
        return None
    c = (o.get('message') or {}).get('content')
    if isinstance(c, list):
        if any(isinstance(x, dict) and x.get('type') == 'tool_result' for x in c):
            return None
        c = ' '.join(x.get('text', '') for x in c if isinstance(x, dict) and x.get('type') == 'text')
    if not isinstance(c, str):
        return None
    c = re.sub(r'<system-reminder>.*?</system-reminder>', '', c, flags=re.S).strip()
    if not c or c.startswith(('<command-', '<local-command', '<task-notification', '<system-reminder')):
        return None
    c = ' '.join(c.split())
    c = EMAIL.sub('[email đã che]', c)
    c = SECRET.sub('[bí mật đã che]', c)
    return c if len(c) <= MAX_LEN else c[:MAX_LEN] + '...'


def local(ts):
    return datetime.fromisoformat(ts.replace('Z', '+00:00')).astimezone(TZ)


def commits_between(start, end):
    out = subprocess.run(['git', 'log', '--all', '--format=%h %ad %s', '--date=iso-strict',
                          '--since', start.isoformat(), '--until', end.isoformat()],
                         capture_output=True, text=True, encoding='utf-8').stdout
    return [line for line in out.splitlines() if line.strip()]


def main():
    out_path = sys.argv[1]
    label = sys.argv[2] if len(sys.argv) > 2 else os.environ.get('COMPUTERNAME', 'may-nay')
    sessions = []
    for f in glob.glob(os.path.join(project_dir('.'), '*.jsonl')):
        prompts, models, first, last = [], set(), None, None
        for line in open(f, encoding='utf-8', errors='replace'):
            try:
                o = json.loads(line)
            except ValueError:
                continue
            ts = o.get('timestamp')
            if ts:
                first = first or local(ts)
                last = local(ts)
            m = (o.get('message') or {}).get('model')
            if o.get('type') == 'assistant' and m and not m.startswith('<'):
                models.add(m)
            t = user_text(o)
            if t and ts:
                prompts.append((local(ts), t))
        if prompts:
            sessions.append((first, last, sorted(models), prompts, f))
    sessions.sort()
    with open(out_path, 'w', encoding='utf-8') as w:
        w.write(f'Minh chứng sử dụng Claude Code — máy: {label}\n')
        w.write('Giờ GMT+7. Chỉ gồm dòng người dùng gõ; email/bí mật đã che; prompt > 600 ký tự bị cắt.\n')
        w.write(f'Tạo bởi script/tests/export-ai-prompts.py lúc {datetime.now(TZ):%Y-%m-%d %H:%M}.\n')
        w.write(f'Số phiên: {len(sessions)}, số prompt: {sum(len(s[3]) for s in sessions)}\n')
        for first, last, models, prompts, f in sessions:
            w.write('\n' + '=' * 70 + '\n')
            w.write(f'Phiên: {os.path.basename(f)[:8]}\n')
            w.write(f'Thời gian: {first:%Y-%m-%d %H:%M} -> {last:%Y-%m-%d %H:%M}\n')
            w.write(f'Model: {", ".join(models) or "(không ghi)"}\n')
            cs = commits_between(first, last)
            w.write(f'Commit trong khoảng phiên: {len(cs)}\n')
            for c in cs[:15]:
                w.write(f'  {c}\n')
            w.write('--- Yêu cầu đã gửi ---\n')
            for ts, t in prompts:
                w.write(f'[{ts:%Y-%m-%d %H:%M}] {t}\n')
    print(f'{len(sessions)} phiên -> {out_path}')


if __name__ == '__main__':
    main()
