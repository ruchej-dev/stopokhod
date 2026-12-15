import sqlite3, math, sys, statistics, json
DB=sys.argv[1] if len(sys.argv)>1 else 'device_dump/stopokhod.db'
con=sqlite3.connect(DB)
con.row_factory=sqlite3.Row
def hav(lat1,lon1,lat2,lon2):
    R=6371000.0
    p1,p2=math.radians(lat1),math.radians(lat2)
    dp=math.radians(lat2-lat1); dl=math.radians(lon2-lon1)
    a=math.sin(dp/2)**2+math.cos(p1)*math.cos(p2)*math.sin(dl/2)**2
    return 2*R*math.asin(min(1,math.sqrt(a)))
for sid in [r['id'] for r in con.execute('select id from workout_session order by id')]:
    pts=list(con.execute('select point_index,elapsed_ms,latitude,longitude,accuracy_m from workout_track_point where session_id=? order by point_index',(sid,)))
    print(f'\n=== session {sid}: {len(pts)} points')
    if len(pts)<2: continue
    speeds=[]
    bad=[]
    for i in range(1,len(pts)):
        a,b=pts[i-1],pts[i]
        dt=(b['elapsed_ms']-a['elapsed_ms'])/1000.0
        d=hav(a['latitude'],a['longitude'],b['latitude'],b['longitude'])
        v=d/dt if dt>0 else 0
        speeds.append(v)
        if v>6.0 or d>100:
            bad.append((i,a,b,d,dt,v*3.6))
    print(' duration_s', (pts[-1]['elapsed_ms']-pts[0]['elapsed_ms'])/1000.0, 'raw_len_m', round(sum(hav(pts[i-1]['latitude'],pts[i-1]['longitude'],pts[i]['latitude'],pts[i]['longitude']) for i in range(1,len(pts))),1))
    print(' median_speed_kmh', round(statistics.median(speeds)*3.6,2), 'p95', round(sorted(speeds)[int(len(speeds)*.95)]*3.6,2), 'max', round(max(speeds)*3.6,2))
    print(' acc median', statistics.median(p['accuracy_m'] for p in pts), 'p90', sorted(p['accuracy_m'] for p in pts)[int(len(pts)*.9)], 'max', max(p['accuracy_m'] for p in pts))
    print(' bad segments (>6m/s or >100m):', len(bad))
    for i,a,b,d,dt,v in bad[:40]:
        print(f'  idx {i-1}->{i} t={a["elapsed_ms"]/1000:.1f}->{b["elapsed_ms"]/1000:.1f} dt={dt:.2f}s d={d:.1f}m v={v*3.6:.1f}km/h acc={a["accuracy_m"]}->{b["accuracy_m"]}')
    # dt distribution
    dts=[(pts[i]['elapsed_ms']-pts[i-1]['elapsed_ms'])/1000 for i in range(1,len(pts))]
    print(' dt min/med/p95/max', round(min(dts),3), round(statistics.median(dts),2), round(sorted(dts)[int(len(dts)*.95)],2), round(max(dts),2))
    # accuracy and jumps correlation
