"""Nico Cortex 1.0 | Offline source navigation. Run with --help."""
import argparse
import ast
import collections
import datetime
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

EXT = {'.kt','.kts','.java','.py','.js','.jsx','.ts','.tsx'}
SKIP = {'build','dist','target','node_modules','vendor','generated','out','__pycache__','venv'}
DECL = re.compile(r'\b(?:class|interface|object|enum|record|function|fun)\s+(?:<[^>]+>\s*)?(?:[\w?.<>]+\.)*(\w+)|\b(?:let|const|var)\s+(\w+)\s*=\s*(?:async\s*)?[^;\n]*?=>|^\s*(?:(?:private|public|protected|static|final|override|abstract|synchronized|default)\s+)*(?!return\b|throw\b|new\b)[\w<>\[\].?,]+\s+(\w+)\s*\(',re.M)
MASK = re.compile(r'//[^\n]*|/\*.*?\*/|""".*?"""|"(?:\\.|[^"\\])*"|\x27(?:\\.|[^\x27\\])*\x27',re.S)
CALL = re.compile(r'\b([A-Za-z_]\w*)\s*(?:<[^<>\n]*>)?\s*\(')

def digest(data):
    return hashlib.sha256(data).hexdigest()

def symbol(name, line, end, calls, body):
    return dict(name=name,line=line,end=end,calls=sorted(set(calls)-{name}),
                fingerprint=digest(body.encode()) if len(body)>=80 else None)

def parse(src, ext):
    if ext=='.py':
        result=[]
        for n in ast.walk(ast.parse(src)):
            if isinstance(n,(ast.FunctionDef,ast.AsyncFunctionDef,ast.ClassDef)):
                calls=[getattr(c.func,'id',getattr(c.func,'attr','')) for c in ast.walk(n) if isinstance(c,ast.Call)]
                result.append(symbol(n.name,n.lineno,n.end_lineno,calls,ast.dump(ast.Module(body=n.body,type_ignores=[]))))
        return result
    clean=MASK.sub(lambda m:'\n'*m[0].count('\n'),src)
    stack=[]
    ends={}
    for m in re.finditer('[{}]',clean):
        if m[0]=='{':
            stack.append(m.start())
        elif stack:
            ends[stack.pop()]=m.end()
    result=[]
    decl=re.compile(DECL.pattern.split('|^')[0],re.M) if ext in {'.kt','.kts'} else DECL
    for m in decl.finditer(clean):
        if m[1] in {'class','interface','object'}:
            continue
        name=next(g for g in m.groups() if g)
        start=m.start(m.lastindex)
        offset=m.end()
        if m[1] and clean[offset:].lstrip().startswith('('):
            depth=0
            for i in range(clean.index('(',offset),len(clean)):
                depth+=(clean[i]=='(')-(clean[i]==')')
                if not depth:
                    offset=i+1
                    break
        tail=clean[offset:]
        match=re.search(r'[;{=]|\n(?=\s*(?:fun|class|private|public|@|override)\b)',tail)
        stop=clean.find('\n',start)
        stop=len(clean) if stop<0 else stop
        body=''
        if match:
            pos=offset+match.start()
            if pos in ends:
                stop=ends[pos]
                body=clean[pos:stop]
            elif clean[pos]=='=':
                stop=clean.find('\n',pos)
                stop=len(clean) if stop<0 else stop
                body=clean[pos:stop]
        line=clean.count('\n',0,start)+1
        if re.search(r'\b(class|object|interface)\s+$',clean[m.start():start]):
            body=''
            stop=start
        calls=CALL.findall(body)+re.findall(r'\b([A-Z]\w*)\.',body)
        result.append(symbol(name,line,line+clean.count('\n',start,stop),calls,' '.join(body.split())))
    return result

def atomic(path, data):
    path.parent.mkdir(parents=True,exist_ok=True)
    with tempfile.NamedTemporaryFile('w',dir=path.parent,delete=False,encoding='utf8') as out:
        out.write(data)
    os.replace(out.name,path)

def scan(root):
    cache=Path.home()/'.nico-cortex'/(digest(str(root).encode())+'.json')
    try:
        old=json.loads(cache.read_text(encoding='utf8'))
    except (OSError,ValueError):
        old={}
    index={}
    changed=0
    for folder,dirs,files in os.walk(root):
        dirs[:]=sorted(d for d in dirs if not d.startswith('.') and d not in SKIP and not (Path(folder)/d).is_symlink())
        for f in sorted(files):
            p=Path(folder)/f
            key=p.relative_to(root).as_posix()
            if p.is_symlink() or p.suffix not in EXT or key.startswith('tools/cortex/') or f.startswith('.') or '.min.' in f:
                continue
            try:
                data=p.read_bytes()
                h=digest(b'v3'+data)
                if old.get(key,{}).get('hash')==h:
                    index[key]=old[key]
                else:
                    index[key]=dict(hash=h,symbols=parse(data.decode('utf-8-sig'),p.suffix))
                    changed+=1
            except (OSError,SyntaxError,UnicodeError) as e:
                print('Skipped',key,e)
    atomic(cache,json.dumps(index))
    return index,changed

def graph(index):
    nodes={}
    names=collections.defaultdict(list)
    for file,item in index.items():
        for s in item['symbols']:
            key=f"{file}:{s['line']} {s['name']}"
            nodes[key]=s
            names[s['name']].append(key)
    outgoing=collections.defaultdict(set)
    incoming=collections.defaultdict(set)
    for key,s in nodes.items():
        for call in s['calls']:
            for target in names.get(call,[]):
                outgoing[key].add(target)
                incoming[target].add(key)
    return nodes,outgoing,incoming

def terms(s):
    return set(re.findall('[a-z0-9]+',re.sub('([a-z])([A-Z])',r'\1 \2',s).lower()))

def git(root,*args):
    try:
        return subprocess.check_output(['git','-C',str(root),*args],stderr=subprocess.DEVNULL,text=True,errors='replace').strip()
    except (OSError,subprocess.CalledProcessError):
        return ''

def run(root,a):
    memory=root/'CORTEX_MEMORY.md'
    report=root/'CORTEX_MAP.md'
    if memory.is_symlink() or report.is_symlink():
        raise SystemExit('Refusing linked output')
    if a.action=='note':
        if not a.query.strip():
            raise SystemExit('Supply a note')
        with memory.open('a',encoding='utf8') as f:
            print('-',datetime.date.today(),git(root,'rev-parse','--short','HEAD'),a.kind,' '.join(a.query.split()),file=f)
        return 'Saved '+str(memory)
    index,changed=scan(root)
    nodes,out,inc=graph(index)
    lines=[f'{root.name} | {len(index)} files | {len(nodes)} symbols | {sum(map(len,out.values()))} possible links | {changed} parsed']
    if a.action=='map' or (report.is_file() and report.read_text(encoding='utf8').startswith('# Nico Cortex generated map')):
        title='# Nico Cortex generated map'
        if report.exists() and not report.read_text(encoding='utf8').startswith(title):
            raise SystemExit('Existing map is user-owned')
        content=(title+'\n\nCandidate calls by name. Verify in source.\n\n'+'\n'.join('- '+k+' → '+', '.join(sorted(out[k])) for k in sorted(nodes))+'\n')
        if not report.exists() or report.read_text(encoding='utf8')!=content:
            atomic(report,content)
        if a.action=='map':
            lines.append(str(report))
    if a.action=='duplicates':
        groups=collections.defaultdict(list)
        for k,s in nodes.items():
            if s['fingerprint']:
                groups[s['fingerprint']].append(k)
        lines.extend(' ≈ '.join(v) for v in groups.values() if len(v)>1)
    elif a.action=='resume':
        for file in ['PROGRESS.md','UPDATE.md','BUG_TRACKER.md','CORTEX_MEMORY.md']:
            p=root/file
            if p.is_file() and not p.is_symlink():
                data=p.read_text(encoding='utf8')
                lines.append(file+'\n'+(data[-900:] if p==memory else data[:900]))
        lines.append(git(root,'log','-4','--oneline'))
        lines.append(git(root,'status','--short')[:500])
    elif a.action in ('find','impact'):
        q=terms(a.query)
        if not q:
            raise SystemExit('Supply a symbol or search terms')
        def score(k):
            name=nodes[k]['name']
            return 100*(name.lower()==a.query.lower())+5*len(q & terms(name))+len(q & terms(k))
        ranked=sorted((k for k in nodes if score(k)),key=lambda k:(-score(k),k))
        if memory.exists():
            lines.extend(x for x in memory.read_text(encoding='utf8').splitlines() if q & terms(x))
        if not ranked:
            lines.append('No matching symbols')
        exact=[k for k in ranked if nodes[k]['name'].lower()==a.query.lower()]
        for k in (exact or ranked[:a.limit]):
            lines.append(k)
            if a.action=='impact':
                seen={k}
                layer={k}
                for depth in range(1,a.depth+1):
                    layer={t for x in layer for t in inc[x]}-seen
                    seen.update(layer)
                    lines.extend(f'  caller {depth} '+t for t in sorted(layer))
            else:
                for label,links in [('calls',out[k]),('called by',inc[k])]:
                    lines.extend('  '+label+' '+x for x in sorted(links)[:4])
                file=k.split(':')[0]
                if a.history:
                    lines.append(git(root,'log','-2','--oneline','--',file))
                if a.lines:
                    s=nodes[k]
                    lines.extend((root/file).read_text(encoding='utf8').splitlines()[s['line']-1:min(s['end'],s['line']+a.lines-1)])
    return '\n'.join(lines)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('action',choices=['index','find','impact','duplicates','map','note','resume'])
    p.add_argument('query',nargs='?',default='')
    p.add_argument('--root',action='append',type=Path,help='Repeat for multiple projects')
    p.add_argument('--budget',type=int,default=1200,help='Approximate tokens at four characters each')
    p.add_argument('--lines',type=int,default=0)
    p.add_argument('--depth',type=int,default=2)
    p.add_argument('--limit',type=int,default=6)
    p.add_argument('--history',action='store_true')
    p.add_argument('--kind',choices=['bug','fix','feature','decision','checkpoint'],default='checkpoint')
    a=p.parse_args()
    roots=a.root or [Path.cwd()]
    if min(a.lines,a.depth,a.limit)<0 or a.budget<32 or not all(x.is_dir() for x in roots):
        p.error('Check project paths, counts and budget (minimum 32)')
    for root in roots:
        data=run(root.resolve(),a)
        cap=4*a.budget//len(roots)
        if len(data)>cap-48:
            data=data[:max(0,cap-66)]+'\n[truncated]'
        print(data,f'\n~{(len(data)+3)//4} tokens (estimate)')

if __name__=='__main__':
    main()
