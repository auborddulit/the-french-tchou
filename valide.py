import sqlite3, zipfile, io, csv, re, os, time, datetime
t0=time.time()
z=zipfile.ZipFile('gtfs.zip')
def rows(n):
    with z.open(n) as f:
        yield from csv.DictReader(io.TextIOWrapper(f, encoding='utf-8-sig'))
def uic(s):
    m=re.search(r'(\d{6,9})$', s); return int(m.group(1)) if m else None
def mode(sid):
    m=re.match(r'^StopPoint:OCE(.+)-\d+$', sid); return m.group(1) if m else 'Train'
if os.path.exists('t.db'): os.remove('t.db')
d=sqlite3.connect('t.db')
d.executescript("""PRAGMA journal_mode=OFF; PRAGMA synchronous=OFF;
CREATE TABLE stops(uic INTEGER PRIMARY KEY, name TEXT, fold TEXT);
CREATE TABLE trips(tid INTEGER PRIMARY KEY, trip_id TEXT, number TEXT, service TEXT, mode TEXT);
CREATE TABLE dates(service TEXT, date INTEGER);
CREATE TABLE times(tid INTEGER, seq INTEGER, uic INTEGER, arr INTEGER, dep INTEGER, pickup INTEGER, dropoff INTEGER);""")
for r in rows('stops.txt'):
    if r['location_type']=='1': d.execute('INSERT OR REPLACE INTO stops VALUES(?,?,?)',(uic(r['stop_id']),r['stop_name'],r['stop_name'].lower()))
tids={}
for i,r in enumerate(rows('trips.txt'),1):
    tids[r['trip_id']]=i; d.execute('INSERT INTO trips VALUES(?,?,?,?,?)',(i,r['trip_id'],r['trip_headsign'],r['service_id'],''))
for r in rows('calendar_dates.txt'):
    if r['exception_type']=='1': d.execute('INSERT INTO dates VALUES(?,?)',(r['service_id'],int(r['date'])))
def secs(h):
    p=h.split(':'); return int(p[0])*3600+int(p[1])*60+int(p[2])
for r in rows('stop_times.txt'):
    tid=tids.get(r['trip_id'])
    if tid is None: continue
    d.execute('INSERT INTO times VALUES(?,?,?,?,?,?,?)',(tid,int(r['stop_sequence']),uic(r['stop_id']),secs(r['arrival_time']),secs(r['departure_time']),int(r['pickup_type'] or 0),int(r['drop_off_type'] or 0)))
    if r['stop_sequence']=='0': d.execute('UPDATE trips SET mode=? WHERE tid=?',(mode(r['stop_id']),tid))
d.executescript("""CREATE INDEX i_times_stop ON times(uic, dep); CREATE INDEX i_times_trip ON times(tid, seq);
CREATE INDEX i_trips_number ON trips(number); CREATE INDEX i_dates ON dates(service, date);""")
d.commit()
print('import', round(time.time()-t0,1),'s, base', os.path.getsize('t.db')//1000000,'Mo')
print('modes', d.execute('SELECT mode,count(*) FROM trips GROUP BY mode').fetchall())
print('nb trains 7882 par jour', d.execute("SELECT c.date,count(*) FROM trips t JOIN dates c ON c.service=t.service WHERE t.number='7882' GROUP BY c.date LIMIT 5").fetchall())
day=d.execute("SELECT min(c.date) FROM trips t JOIN dates c ON c.service=t.service WHERE t.number='7882'").fetchone()[0]
for tid,tripid in d.execute("SELECT t.tid,t.trip_id FROM trips t JOIN dates s ON s.service=t.service AND s.date=? WHERE t.number=?",(str(day),'7882')).fetchall():
    print(day, tripid[:40], d.execute("SELECT x.seq,x.uic,COALESCE(s.name,x.uic),x.arr,x.dep FROM times x LEFT JOIN stops s ON s.uic=x.uic WHERE x.tid=? ORDER BY x.seq",(str(tid),)).fetchall())
today=int(datetime.date.today().strftime('%Y%m%d'))
for col,flag,order in [('dep','x.pickup != 1','DESC'),('arr','x.dropoff != 1','ASC')]:
    t1=time.time()
    q=f"""SELECT x.tid, t.trip_id, t.number, t.mode, x.{col},
      (SELECT COALESCE(s.name, y.uic) FROM times y LEFT JOIN stops s ON s.uic = y.uic WHERE y.tid = x.tid ORDER BY y.seq {order} LIMIT 1)
      FROM times x JOIN trips t ON t.tid = x.tid JOIN dates c ON c.service = t.service AND c.date = ?
      WHERE x.uic = ? AND x.{col} BETWEEN ? AND ? AND {flag} ORDER BY x.{col} LIMIT 20"""
    r=d.execute(q,(str(today),'87686006',str(8*3600),str(12*3600))).fetchall()
    print(col, round((time.time()-t1)*1000),'ms', [(a[2],a[3],a[4]//3600,(a[4]%3600)//60,a[5]) for a in r][:8])
print('recherche', d.execute("SELECT uic,name FROM stops WHERE fold LIKE ? ORDER BY (fold LIKE ?) DESC, length(name) LIMIT 8",('%montpellier%','montpellier%')).fetchall())
