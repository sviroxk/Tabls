"""Build the bundled symbol index from Nasdaq Trader nasdaqlisted and otherlisted snapshots."""
import gzip, re, sys
from pathlib import Path
from collections import Counter
rows={}
for src in sys.argv[1:]:
    file=Path(src)
    nasdaq=file.name=="nasdaqlisted.txt"
    for line in file.read_text(encoding='latin1').splitlines()[1:]:
        parts=line.split('|')
        code,name=parts[:2]
        if not re.fullmatch(r'[A-Z]{1,6}(?:\.[AB])?',code) or parts[3 if nasdaq else 6]!='N':continue
        is_etf=parts[6 if nasdaq else 4]=='Y'
        if not is_etf and not re.search(r'common (stock|shares)|ordinary shares|american deposit[oa]ry|\bADR\b|class [AB] shares',name,re.I):continue
        if not is_etf and re.search(r'\b(warrants?|rights|preferred|units|notes|debentures)\b',name,re.I):continue
        name=re.sub(r' (?:- )?(?:class [A-Z] )?(?:common stock|ordinary shares|common shares|american deposit[oa]ry shares).*','',name,flags=re.I).strip()
        if name: rows[code]=(int(is_etf),name)
assert len(rows)>5000
raw=''.join(f'{k}|{t}|{n}\n' for k,(t,n) in sorted(rows.items()))
Path('app/src/main/assets/symbols.gz').write_bytes(gzip.compress(raw.encode(),mtime=0))
print(Counter(t for t,n in rows.values()))
