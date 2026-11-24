import re,sys
def colors(path):
    out={}; name=None
    for line in open(path):
        m=re.match(r'\s+resource 0x[0-9a-f]+ color/(\S+)',line)
        if m: name=m.group(1); continue
        if name:
            v=re.search(r'\(\)\s+(#[0-9a-f]{8})',line)
            if v and name not in out: out[name]=v.group(1)
            if re.match(r'\s+resource',line) or not line.startswith('      '): name=None
    return out
c=colors(sys.argv[1]); pat=re.compile(sys.argv[2],re.I) if len(sys.argv)>2 else None
for k,v in sorted(c.items()):
    if (pat is None or pat.search(k) or pat.search(v)) and not k.startswith(('abc_','mtrl_','design_','material_','m3_','androidx_','cardview','notification_','switch_thumb','dim_','bright_','button_material','highlighted_text','foreground_material','background_material','ripple_material','secondary_text','primary_text','hint_','error_color_material')): print(f"{k:55s} {v}")
