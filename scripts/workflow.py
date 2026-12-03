#!/usr/bin/env python3
import argparse, hashlib, json, re, shutil, subprocess
from pathlib import Path

def git(*args):
    return subprocess.check_output(['git', *args], text=True).strip()
def require(ok, msg):
    if not ok: raise SystemExit(msg)
def main():
    p=argparse.ArgumentParser(); p.add_argument('action', choices=['new','approve','check','submit','rework','accept']); p.add_argument('task'); a=p.parse_args()
    require(re.fullmatch(r'TASK-[0-9]+',a.task), 'Invalid task ID')
    root=Path(git('rev-parse','--show-toplevel')); d=root/'specs'/a.task; f=d/'status.json'
    names=['spec.md','plan.md','tasks.md']
    def hashes(): return {n:hashlib.sha256((d/n).read_bytes()).hexdigest() for n in names}
    def clean(): require(not git('status','--porcelain'), 'Commit or resolve working tree changes first')
    if a.action=='new':
        d.mkdir(parents=True,exist_ok=False)
        for n in names: shutil.copyfile(root/'.ai/templates'/n,d/n)
        s={'task':a.task,'status':'DRAFT','attempt':0}
    else:
        s=json.loads(f.read_text()); st=s['status']
        if a.action == 'check' and st == 'DRAFT':
            print(st)
            return
        if a.action!='approve': require(s.get('hashes')==hashes(),'Frozen specification changed')
        if a.action=='check': print(st); return
        if a.action=='approve':
            require(st=='DRAFT','Expected DRAFT'); clean()
            s.update(status='APPROVED',base=git('rev-parse','HEAD'),hashes=hashes())
        elif a.action=='submit':
            require(st in ['APPROVED','REWORK_REQUIRED'],'Not ready to submit'); clean()
            require((d/'implementation.md').is_file(),'Missing implementation report')
            s.update(status='READY_FOR_REVIEW',candidate=git('rev-parse','HEAD'),attempt=s['attempt']+1)
        elif a.action=='rework':
            require(st=='READY_FOR_REVIEW' and (d/'review.md').is_file(),'Missing review'); s['status']='REWORK_REQUIRED'
        elif a.action=='accept':
            require(st=='READY_FOR_REVIEW' and (d/'review.md').is_file(),'Missing review')
            require(input('Human confirms candidate reviewed, all AC passed? type YES: ')=='YES','Not accepted'); s['status']='ACCEPTED'
    f.write_text(json.dumps(s,indent=2)+'\n'); print(s['status'])
if __name__=='__main__': main()
