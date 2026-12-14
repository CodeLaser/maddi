#!/usr/bin/env python3
"""
Hand edits of composed library hints: the independence of a parameter, where the composed hint is wrong.

1. Parameters that a method may return. maddi links a method's result to an argument it returns when it analyses
   the source, but the hints composed from that analysis do not say so: the hint printer writes
   @Independent(dependentReturnValue = true) only from a value that the analysis of source code never fills
   (maddi-mod#222, TestReturnedArgumentModified). A project analysed against such a hint computes
   `c.getList("k", l).add("x")` as leaving `l` unmodified.
     dependentReturnValue = true  the method may return the argument itself, or a view that writes into it;
     hcReturnValue = true         the method may return objects that are part of the argument (nodes of a tree,
                                  elements of a list), in a new container.
   Found by a scan of the library's public methods whose return expression reaches a parameter (directly, through
   a local variable, a cast, a conditional or another method), each hit read in the source.
2. Parameters whose elements the receiver keeps, where maddi computes the parameter fully independent of the
   receiver (maddi-mod#222, TestCopiedListElementsShared):
     hc = true                    the receiver keeps objects that are part of the argument, not the argument.

The library's .md lists every entry with the reason.

usage: independence-hint-edits.py <maddi-aapi-archive/src/main/java/io/codelaser/maddi/aapi/archive/libs>
Run it after copying freshly composed hints, before compileAnalysisHints. It prints every change, changes nothing
twice, and prints NO MATCH for an entry that matches no method in a library folder that exists.
"""
import re,sys,glob,os
D,H,HC='dependentReturnValue','hcReturnValue','hc'
P=['boolean','byte','short','int','long','float','double']
O=['BigInteger','BigDecimal','URL','Date','Calendar','Locale','Color']
T=[]  # (dir, return-type or None, method, param types, index, attr)
cc='commonsconfiguration'
T+=[(cc,None,'getList',('String','List'),1,D)]
for n in ['Boolean','Byte','Short','Integer','Long','Float','Double']+O:
    T.append((cc,None,'get%sList'%n,('String','List'),1,D))
for n in P+O:
    T.append((cc,None,'get%sArray'%('Int' if n=='int' else n[0].upper()+n[1:]),('String',n+'[]'),1,D))
for n in ['Date','Calendar']:
    T+=[(cc,None,'get%sList'%n,('String','List','String'),1,D),(cc,None,'get%sArray'%n,('String',n+'[]','String'),1,D),
        (cc,None,'get'+n,('String',n),1,D),(cc,None,'get'+n,('String',n,'String'),1,D)]
T+=[(cc,None,'getConfiguration',('Properties',),0,D),(cc,None,'getConfiguration',('ExtendedProperties',),0,D),
    (cc,None,'getMap',('Configuration',),0,D),(cc,None,'convertToHierarchical',('Configuration',),0,D),
    (cc,None,'interpolate',('Object','AbstractConfiguration'),0,D),(cc,None,'toDate',('Object','String'),0,D),
    (cc,None,'toCalendar',('Object','String'),0,D),(cc,None,'toIterator',('Object','char'),0,D),
    (cc,None,'createNodePointer',('QName','Object','Locale'),1,D),(cc,None,'createNodePointer',('NodePointer','QName','Object'),2,D),
    (cc,None,'query',('ConfigurationNode','String'),0,H),(cc,None,'prepareAdd',('ConfigurationNode','String'),0,H),
    (cc,None,'combine',('ConfigurationNode','ConfigurationNode'),0,H),(cc,None,'combine',('ConfigurationNode','ConfigurationNode'),1,H)]
jt='jodatime'
T+=[(jt,None,'getReadableInterval',('ReadableInterval',),0,D)]
for m in ['add','addWrapField','addWrapPartial','set']:
    T.append((jt,'int[]',m,('ReadablePartial','int','int[]','int'),2,D))
T.append((jt,'int[]','set',('ReadablePartial','int','int[]','String','Locale'),2,D))
je='jetty'
T+=[(je,None,'getRequest',('HttpServletRequest',),0,D),(je,None,'order',('List<Resource>',),0,H)]
# 2. the receiver keeps a copy of the list, so the elements: _webFragmentAnnotations.put(resource, new ArrayList(annotations))
T+=[(je,None,'addDiscoveredAnnotations',('Resource','List<DiscoveredAnnotation>'),1,HC)]

PARAM=re.compile(r'^(?P<ann>(?:@\w+(?:\([^)]*\))?\s+)*)(?P<type>[\w.$<>?, \[\]]+?)\s+(?P<name>\w+)$',re.S)
DECL=re.compile(r'(?P<ret>[\w.$<>\[\] ]+?)\s+(?P<name>\w+)\(\s*(?P<params>[^(){};]*(?:\([^)]*\)[^(){};]*)*)\)\s*\{')
def split(ps):
    out,depth,cur=[],0,''
    for ch in ps:
        if ch in '<(': depth+=1
        if ch in '>)': depth-=1
        if ch==',' and depth==0: out.append(cur); cur=''
        else: cur+=ch
    if cur.strip(): out.append(cur)
    return out
root=sys.argv[1]; hits={i:0 for i in range(len(T))}
for lib in sorted({t[0] for t in T}):
    for f in sorted(glob.glob(os.path.join(root,lib,'*.java'))):
        s=open(f).read(); edits=[]
        for m in DECL.finditer(s):
            ps=split(m['params']); parsed=[]
            for p in ps:
                pm=PARAM.match(p.strip())
                if not pm: parsed=None; break
                parsed.append(pm)
            if parsed is None: continue
            types=tuple(re.sub(r'\s+','',pm['type']).replace(',',', ') for pm in parsed)
            ret=(m['ret'].split() or [''])[-1]
            for i,(l,r,name,tt,idx,attr) in enumerate(T):
                if l!=lib or name!=m['name'] or tuple(t.replace(' ','') for t in tt)!=tuple(t.replace(' ','') for t in types): continue
                if r and ret!=r: continue
                hits[i]+=1
                pm=parsed[idx]; start=m.start('params')+m['params'].index(ps[idx])+len(ps[idx])-len(ps[idx].lstrip())
                ann=pm['ann']; new='@Independent(%s = true)'%attr
                if re.search(r'@Independent\b(\([^)]*\))?',ann):
                    nann=re.sub(r'@Independent\b(\([^)]*\))?',new,ann,count=1)
                else: nann=new+' '+ann
                if nann!=ann:
                    edits.append((start,start+len(ann),nann))
                    print(f"{os.path.relpath(f,root)}:{s[:start].count(chr(10))+1}: {name}{tt} param {idx}: {ann.strip()} -> {nann.strip()}")
        for a,b,t in sorted(set(edits),reverse=True): s=s[:a]+t+s[b:]
        if edits: open(f,'w').write(s)
missing=[T[i] for i,c in hits.items() if c==0]
present=sorted({t[0] for t in T if os.path.isdir(os.path.join(root,t[0]))})
missing=[t for t in missing if t[0] in present]
for t in missing: print('NO MATCH', t)
