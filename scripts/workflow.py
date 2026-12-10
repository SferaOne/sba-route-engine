#!/usr/bin/env python3
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path


commands = [
    ("check", "{TASK-[0-9]}", "Проверка статуса задачи"),
    ("new", "{TASK-[0-9]}", "Создание задачи, состояние DRAFT (начальное)"),
    ("approve", "{TASK-[0-9]}", "Спека принята по задаче, задача переведена в готовность к реализации, статус APPROVED"),
    ("submit", "{TASK-[0-9]}", "Задача реализована, готова к ревью, статус READY_FOR_REVIEW"),
    ("rework", "{TASK-[0-9]}", "Задача требует доработки, статус REWORK_REQUIRED"),
    ("accept", "{TASK-[0-9]}", "Задача реализована и принята, статус ACCEPTED"),
    ("help", "            ", "Помощь по командам, справка")
]


class WorkflowError(Exception):
    pass


class WorkflowParser(argparse.ArgumentParser):
    def error(self, message):
        self.fail(message, 2)

    def fail(self, message, status):
        print(f"{self.prog}: error: {message}\n", file=sys.stderr)
        self.print_help(file=sys.stderr)
        self.exit(status)


def git(*args):
    return subprocess.check_output(['git', *args], text=True).strip()


def require(ok, msg):
    if not ok:
        raise WorkflowError(msg)


def main():
    command_help = "\n".join(f"{cmd:<12} | {args:<10} | {desc}" for cmd, args, desc in commands)
    p = WorkflowParser(
        formatter_class=argparse.RawDescriptionHelpFormatter,
        epilog=f"{'System alias':<12} | {'Arguments':<10}   | Description\n{command_help}",
    )
    p.add_argument('action', choices=['new', 'approve', 'check', 'submit', 'rework', 'accept', 'help'])
    p.add_argument('task', nargs='?', metavar='TASK-ID', help='идентификатор задачи, например TASK-004')
    a = p.parse_args()
    if a.action == 'help':
        if a.task is not None:
            p.error('help does not take a task ID')
        p.print_help()
        return
    if a.task is None:
        p.error('task ID is required')
    if not re.fullmatch(r'TASK-[0-9]+', a.task):
        p.error('Invalid task ID')

    try:
        root = Path(git('rev-parse', '--show-toplevel'));
        d = root / 'specs' / a.task;
        f = d / 'status.json'
        names = ['spec.md', 'plan.md', 'tasks.md']

        def hashes():
            return {n: hashlib.sha256((d / n).read_bytes()).hexdigest() for n in names}

        def clean():
            require(not git('status', '--porcelain'), 'Commit or resolve working tree changes first')

        if a.action == 'new':
            d.mkdir(parents=True, exist_ok=False)
            for n in names: shutil.copyfile(root / '.ai/templates' / n, d / n)
            s = {'task': a.task, 'status': 'DRAFT', 'attempt': 0}
        else:
            s = json.loads(f.read_text());
            st = s['status']
            if a.action == 'check' and st == 'DRAFT':
                print(st)
                return
            if a.action != 'approve': require(s.get('hashes') == hashes(), 'Frozen specification changed')
            if a.action == 'check': print(st); return
            if a.action == 'approve':
                require(st == 'DRAFT', 'Expected DRAFT');
                clean()
                s.update(status='APPROVED', base=git('rev-parse', 'HEAD'), hashes=hashes())
            elif a.action == 'submit':
                require(st in ['APPROVED', 'REWORK_REQUIRED'], 'Not ready to submit');
                clean()
                require((d / 'implementation.md').is_file(), 'Missing implementation report')
                s.update(status='READY_FOR_REVIEW', candidate=git('rev-parse', 'HEAD'), attempt=s['attempt'] + 1)
            elif a.action == 'rework':
                require(st == 'READY_FOR_REVIEW' and (d / 'review.md').is_file(), 'Missing review');
                s['status'] = 'REWORK_REQUIRED'
            elif a.action == 'accept':
                require(st == 'READY_FOR_REVIEW' and (d / 'review.md').is_file(), 'Missing review')
                require(input('Human confirms candidate reviewed, all AC passed? type YES: ') == 'YES', 'Not accepted');
                s['status'] = 'ACCEPTED'
        f.write_text(json.dumps(s, indent=2) + '\n');
        print(s['status'])
    except (WorkflowError, OSError, subprocess.CalledProcessError, json.JSONDecodeError, UnicodeError, EOFError) as err:
        p.fail(err, 1)


if __name__ == '__main__': main()
