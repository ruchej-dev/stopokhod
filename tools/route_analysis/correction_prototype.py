import sqlite3, math, statistics, json, sys

R_EARTH=6371000.0
def hav(lat1,lon1,lat2,lon2):
    p1,p2=math.radians(lat1),math.radians(lat2)
    dp=math.radians(lat2-lat1); dl=math.radians(lon2-lon1)
    a=math.sin(dp/2)**2+math.cos(p1)*math.cos(p2)*math.sin(dl/2)**2
    return 2*R_EARTH*math.asin(min(1,math.sqrt(a)))

def matmul(A,B):
    return [[sum(A[i][k]*B[k][j] for k in range(len(B))) for j in range(len(B[0]))] for i in range(len(A))]
def transpose(A): return [list(r) for r in zip(*A)]
def matvec(A,v): return [sum(A[i][k]*v[k] for k in range(len(v))) for i in range(len(A))]
def add(A,B): return [[A[i][j]+B[i][j] for j in range(len(A[0]))] for i in range(len(A))]
def sub(A,B): return [[A[i][j]-B[i][j] for j in range(len(A[0]))] for i in range(len(A))]
def inv2(M):
    det=M[0][0]*M[1][1]-M[0][1]*M[1][0]
    return [[M[1][1]/det,-M[0][1]/det],[-M[1][0]/det,M[0][0]/det]]
def inv4(M):
    # gaussian elimination
    n=4; A=[row[:]+[1.0 if i==j else 0.0 for j in range(n)] for i,row in enumerate(M)]
    for col in range(n):
        piv=max(range(col,n),key=lambda r:abs(A[r][col]))
        A[col],A[piv]=A[piv],A[col]
        p=A[col][col]
        if abs(p)<1e-12: raise ValueError('singular')
        A[col]=[v/p for v in A[col]]
        for r in range(n):
            if r!=col and abs(A[r][col])>1e-15:
                f=A[r][col]
                A[r]=[A[r][k]-f*A[col][k] for k in range(2*n)]
    return [row[n:] for row in A]

def prefilter(pts, max_speed=6.5, max_acc=30.0):
    acc=[]
    rejected=[]
    for p in pts:
        if p['accuracy_m']>max_acc:
            rejected.append((p['point_index'],'accuracy',p['accuracy_m'])); continue
        if not acc:
            acc.append(p); continue
        last=acc[-1]
        dt=(p['elapsed_ms']-last['elapsed_ms'])/1000.0
        d=hav(last['latitude'],last['longitude'],p['latitude'],p['longitude'])
        if dt<=0:
            rejected.append((p['point_index'],'dt<=0',dt)); continue
        eff=max(dt,1.0)
        if d > max_speed*eff:
            rejected.append((p['point_index'],'speed',round(d/eff*3.6,1))); continue
        acc.append(p)
    return acc,rejected

def rts(accepted, gate=16.0, accel_sigma=1.2, min_acc_sigma=2.5, max_acc=30.0):
    if len(accepted)<2: return [dict(latitude=p['latitude'],longitude=p['longitude'],elapsed_ms=p['elapsed_ms'],accuracy_m=p['accuracy_m']) for p in accepted],[]
    lat0=accepted[0]['latitude']; lon0=accepted[0]['longitude']
    m_per_lat=110540.0; m_per_lon=111320.0*math.cos(math.radians(lat0))
    def to_xy(p): return ((p['longitude']-lon0)*m_per_lon,(p['latitude']-lat0)*m_per_lat)
    def to_ll(x,y): return (lat0+y/m_per_lat, lon0+x/m_per_lon)
    # state [px,py,vx,vy]
    x=[*to_xy(accepted[0]),0.0,0.0]
    P=[[4.0,0,0,0],[0,4.0,0,0],[0,0,25.0,0],[0,0,0,25.0]]
    xs_f=[]; Ps_f=[]; xs_p=[]; Ps_p=[]; Fs=[]; t0=accepted[0]['elapsed_ms']
    tprev=t0
    used=[]
    rejected=[]
    for idx,p in enumerate(accepted):
        t=p['elapsed_ms']
        dt=(t-tprev)/1000.0 if idx>0 else 0.0
        if dt<0: dt=0
        F=[[1,0,dt,0],[0,1,0,dt],[0,0,1,0],[0,0,0,1]]
        q=accel_sigma*accel_sigma
        # continuous white acceleration discretized
        Q=[[0]*4 for _ in range(4)]
        for base in (0,1):
            Q[base][base]=q*dt**4/4
            Q[base][base+2]=q*dt**3/2
            Q[base+2][base]=q*dt**3/2
            Q[base+2][base+2]=q*dt**2
        if idx>0:
            x=matvec(F,x)
            P=add(matmul(matmul(F,P),transpose(F)),Q)
        xs_p.append(x[:]); Ps_p.append([r[:] for r in P]); Fs.append(F)
        z=list(to_xy(p))
        sig=max(p['accuracy_m'],min_acc_sigma)
        R=[[sig*sig,0],[0,sig*sig]]
        # innovation y (2), H P H^T -> P pos block
        HPH=[[P[0][0],P[0][1]],[P[1][0],P[1][1]]]
        S=add(HPH,R)
        y=[z[0]-x[0],z[1]-x[1]]
        Sinv=inv2(S)
        d2=y[0]*(Sinv[0][0]*y[0]+Sinv[0][1]*y[1])+y[1]*(Sinv[1][0]*y[0]+Sinv[1][1]*y[1])
        if idx>0 and d2>gate:
            rejected.append((p['point_index'],'mahal',round(math.sqrt(d2),1)))
            # do not update; keep predicted state
            xs_f.append(x[:]); Ps_f.append([r[:] for r in P]); used.append(p); tprev=t
            continue
        # K = P H^T S^-1 ; H selects first 2 rows, P H^T = [[P00,P01],[P10,P11],[P20,P21],[P30,P31]]
        PHt=[[P[i][0],P[i][1]] for i in range(4)]
        K=matmul(PHt,Sinv)
        dx=[K[i][0]*y[0]+K[i][1]*y[1] for i in range(4)]
        x=[x[i]+dx[i] for i in range(4)]
        # P = (I-KH)P
        KH=[[K[i][0],K[i][1],0,0] for i in range(4)]
        I=[[1 if i==j else 0 for j in range(4)] for i in range(4)]
        P=matmul(sub(I,KH),P)
        xs_f.append(x[:]); Ps_f.append([r[:] for r in P]); used.append(p); tprev=t
    # RTS backward
    xs_s=[s[:] for s in xs_f]
    for k in range(len(xs_f)-2,-1,-1):
        # C = P_f[k] F_{k+1}^T P_pred[k+1]^{-1}
        F=Fs[k+1]
        PFt=matmul(Ps_f[k],transpose(F))
        try: Pp_inv=inv4(Ps_p[k+1])
        except ValueError: continue
        C=matmul(PFt,Pp_inv)
        diff=[xs_s[k+1][i]-xs_p[k+1][i] for i in range(4)]
        xs_s[k]=[xs_f[k][i]+sum(C[i][j]*diff[j] for j in range(4)) for i in range(4)]
    out=[]
    for p,st in zip(used,xs_s):
        lat,lon=to_ll(st[0],st[1])
        out.append(dict(latitude=lat,longitude=lon,elapsed_ms=p['elapsed_ms'],accuracy_m=p['accuracy_m']))
    return out,rejected

def correct_route(pts, max_speed=6.5, max_acc=30.0, gate=16.0):
    acc,rej1=prefilter(pts,max_speed,max_acc)
    sm,rej2=rts(acc,gate=gate)
    return sm,rej1,rej2,acc

if __name__=='__main__':
    con=sqlite3.connect(sys.argv[1] if len(sys.argv)>1 else 'device_dump/stopokhod.db')
    con.row_factory=sqlite3.Row
    for sid in [r['id'] for r in con.execute('select id from workout_session order by id')]:
        pts=[dict(r) for r in con.execute('select point_index,elapsed_ms,latitude,longitude,accuracy_m from workout_track_point where session_id=? order by point_index',(sid,))]
        if not pts: continue
        sm,rej1,rej2,acc=correct_route(pts)
        def stats(r):
            if len(r)<2: return (0,0,0)
            d=sum(hav(r[i-1]['latitude'],r[i-1]['longitude'],r[i]['latitude'],r[i]['longitude']) for i in range(1,len(r)))
            v=[hav(r[i-1]['latitude'],r[i-1]['longitude'],r[i]['latitude'],r[i]['longitude'])/max((r[i]['elapsed_ms']-r[i-1]['elapsed_ms'])/1000.0,1e-9) for i in range(1,len(r))]
            return (round(d), round(max(v)*3.6,1), round(statistics.median(v)*3.6,2))
        print(f'session {sid}: raw n={len(pts)} len/maxv/med={stats(pts)} | accepted={len(acc)} pre-rej={len(rej1)} mahal-rej={len(rej2)} | corrected n={len(sm)} len/maxv/med={stats(sm)}')
        print('  pre-rej reasons:', {r[1]:sum(1 for x in rej1 if x[1]==r[1]) for r in rej1})
        print('  rejected idx:', [r[0] for r in rej1][:15], 'mahal:', [r[0] for r in rej2][:15])
