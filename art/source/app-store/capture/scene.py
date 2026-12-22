"""Stages a saved game on a simulator, then records scripted gestures. Every visible outcome is produced by the app itself.
Imported by takes.py, takes_ipad.py and stills.py; see ../README.md."""
import argparse, datetime as dt, json, os, pathlib, re, shutil, signal, sqlite3, subprocess, sys, time
REPO = pathlib.Path(os.environ.get('SODOGKU_REPO', pathlib.Path(__file__).resolve().parents[4])).resolve(); R = pathlib.Path(__file__).resolve().parent
ORIG = pathlib.Path(os.environ['SCHEMA_DB'])
BID = 'com.sodogku.Sodogku'; GEN = REPO/'libraries/levels/src/commonMain/kotlin/com/sodogku/libraries/levels/generated'
def pack(f): return {int(l.split('|')[0]): l.split('|') for l in re.findall(r'"(\d+\|[^"]+)"', (GEN/f).read_text())}
CAMP, DAILY = pack('CampaignPackData.kt'), pack('DailyPackData.kt')
def daily_for(d): k = sorted(DAILY); return DAILY[k[(d-dt.date(1970,1,1)).days % len(k)]]
sh = lambda *a, **k: subprocess.run(a, check=k.pop('check', True), capture_output=True, text=True, **k).stdout.strip()

def history(upto, today, dailies):
    """A believable run of earlier clears: a miss every third board, so the last two are clean."""
    now = int(time.time()*1000); day = 86400000; rows = []; n = 0
    items = [('Campaign', l) for l in range(1, upto+1)]
    for i in range(dailies): items.insert(len(items)-2-i*4, ('Daily', i))
    total = len(items)
    for i, (mode, l) in enumerate(items):
        back = total-1-i; strikes = 1 if back % 3 == 2 else 0; hour = 19
        size = int(CAMP[l][1]) if mode == 'Campaign' else 6
        paws = (5, 4, 2)[back % 3] if back % 6 != 4 else 4; score = int(size*size*(24 if paws > 3 else 17)+ (i*13) % 40)
        rows.append(dict(mode=mode, level=l, size=size, score=score, paws=paws, ms=(34+size*6+(i*7) % 23)*1000, strikes=strikes, combo=min(size, 5 if size < 7 else 6), at=now-day-back*2700000, hour=hour, streak=0))
    k = 0
    for r in rows:
        if r['mode'] == 'Daily': k += 1; r['streak'] = k
    return rows

def unlocked(rows):
    c = lambda f: sum(1 for r in rows if f(r))
    U = []; seen = {}
    def rung(name, test):
        for i in range(len(rows)):
            if test(rows[:i+1]): U.append((name, rows[i]['at'])); return
    camp = lambda s: sum(r['mode'] == 'Campaign' for r in s); fl = lambda s: sum(r['strikes'] == 0 for r in s); p3 = lambda s: sum(r['paws'] >= 3 for r in s)
    big = lambda s: sum(r['size'] >= 7 for r in s); da = lambda s: sum(r['mode'] == 'Daily' for r in s); mx = lambda s: sum(r['size'] >= 10 for r in s)
    for n, t in (('FirstSteps',1),('GoodDog',10),('OffTheLeash',25),('WellTrained',50),('BestInShow',100),('SeasonedSnout',250)): rung(n, lambda s, t=t: camp(s) >= t)
    for n, t in (('PerfectForm',5),('Spotless',25),('SqueakyClean',100)): rung(n, lambda s, t=t: fl(s) >= t)
    for n, t in (('ThreePawsUp',5),('ShowDog',10),('Pedigree',50),('BlueRibbon',150)): rung(n, lambda s, t=t: p3(s) >= t)
    for n, t in (('GridSeven',7),('GridTen',10)): rung(n, lambda s, t=t: max(r['size'] for r in s) >= t)
    rung('CleanSheet', lambda s: any(r['size'] >= 7 and r['strikes'] == 0 for r in s))
    for n, t in (('BigLeague',10),('HeavyLifting',50)): rung(n, lambda s, t=t: big(s) >= t)
    rung('TenByTenClub', lambda s: mx(s) >= 25)
    for n, t in (('NoHelpNeeded',25),('SelfTaught',100),('AllYourOwnWork',250)): rung(n, lambda s, t=t: len(s) >= t)
    for n, t in (('SoloRun',20),('LongWayRound',50)): rung(n, lambda s, t=t: len(s) >= t)
    rung('FetchDaily', lambda s: da(s) >= 1); rung('ThreeInARow', lambda s: da(s) >= 3)
    rung('SpotlessDaily', lambda s: any(r['mode'] == 'Daily' and r['strikes'] == 0 for r in s))
    rung('TreatMoney', lambda s: max(r['score'] for r in s) >= 450)
    rung('ChainOfFive', lambda s: max(r['combo'] for r in s) >= 5)
    rung('HourWithTheDogs', lambda s: sum(r['ms'] for r in s) >= 3600000)
    return U

def stage(udid, scene, keep_badges=None):
    today = dt.date.today(); shift = 0; level = 57; snap = None; tutorial = True; upto = 56; dailies = 6; played_today = True
    if scene == 'tutorial': tutorial = False; upto = 0; level = 1; dailies = 0
    if scene == 'daily': shift = (dt.date(2026,12,16)-today).days; played_today = False
    m = re.match(r'large(\d*)$', scene)
    if m:
        level, upto = 420, 419; sol = [int(c) for c in CAMP[420][3]]; order = [0,1,2,3,4,5,7,6,8,9]; k = int(m.group(1) or 7)
        snap = dict(levelId=420, isDaily=False, placements=[sol[r] if r in order[:k] else -1 for r in range(10)], manualMarks=[], clearedMarks=[], wrongGuesses=[], strikesTaken=0, score=0, combo=0, bestCombo=0, placementCount=k, elapsedMs=41000, attemptNumber=1, sniffsUsed=0, treatsUsed=0)
        snap['score'] = 28*k; snap['combo'] = snap['bestCombo'] = k
    d = today+dt.timedelta(shift)
    sh('xcrun','simctl','terminate',udid,BID, check=False); time.sleep(.6)
    docs = pathlib.Path(sh('xcrun','simctl','get_app_container',udid,BID,'data'))/'Documents'; docs.mkdir(exist_ok=True)
    now = int(time.time()*1000)
    J = lambda n, o: (docs/n).write_text(json.dumps({'v':1,'d':o}))
    J('app_data.json', dict(hasUserOnboarded=True, hasCompletedTutorial=tutorial, hapticsEnabled=True, hasSeenDailyIntro=True, hasSeenEmptyBoardNote=True, autoMarkEnabled=True, achievementsVisible=True, achievementsSeenAt=now, bones=3, sniffs=3, treats=3, explainedBoosters=['Bone','Sniff','Treat'], boardInProgress=snap, acceptedTermsVersion=1, acceptedPrivacyVersion=1, legalAcceptedAt=now, installId='00000000-0000-4000-8000-00000000feed'))
    J('streak_prompts.json', dict(intentionShown=True, celebratedOn=str(d)))
    J('dev_feedback_fab.json', dict(hidden=True, x=1.0, y=.62))
    J('ad_state.json', dict(firstSeenAtMs=now, levelsSinceLastAd=0, offlineGraceStartedAtMs=0, offlineGraceLevelsSpent=0))
    (docs/'qa_day_shift').write_text(str(shift))
    for s in ('', '-wal', '-shm', '.lck'): (docs/f'sodogku.db{s}').unlink(missing_ok=True)
    src = sqlite3.connect(f'file:{ORIG}/sodogku.db?mode=ro', uri=True); db = sqlite3.connect(docs/'sodogku.db')
    src.backup(db); ver = src.execute('pragma user_version').fetchone()[0]; db.execute(f'pragma user_version={ver}')
    for t in ('level_progress','daily_result','score_event','achievement_fact','achievement_unlock','play_day'): db.execute(f'delete from {t}')
    rows = history(upto, d, dailies) if upto else []
    for i, r in enumerate(rows):
        db.execute('insert into achievement_fact(key,levelId,mode,size,completed,score,paws,timeMs,strikes,bestCombo,sniffsUsed,treatsUsed,firstClear,previousBestPaws,dailyStreakDays,localHour,finishedAt) values(?,?,?,?,1,?,?,?,?,?,0,0,1,0,?,?,?)',
            (f"{r['mode']}:{r['level']}:{r['at']}", r['level'], r['mode'], r['size'], r['score'], r['paws'], r['ms'], r['strikes'], r['combo'], r['streak'], r['hour'], r['at']))
        db.execute('insert into score_event(atMillis,points) values(?,?)', (r['at'], r['score']))
        if r['mode'] == 'Campaign': db.execute("insert into level_progress values(?,'Completed',?,?,?,1,?,?)", (r['level'], r['score'], r['paws'], r['ms'], r['at'], r['at']))
        else:
            dd = d-dt.timedelta(dailies-r['level']); b = daily_for(dd)
            db.execute("insert or ignore into daily_result values(?,?,'Completed',?,?,?)", (str(dd), int(b[0]), r['score'], r['paws'], r['ms']))
    for a, t in (keep_badges or unlocked(rows)) if rows else []: db.execute('insert or ignore into achievement_unlock values(?,?,?)', (a, t, t))
    if upto: db.execute("insert or ignore into level_progress values(?,'Unlocked',0,0,0,0,0,0)", (level,))
    for i in range(0 if played_today else 1, dailies+1): db.execute('insert or ignore into play_day values(?)', (str(d-dt.timedelta(i)),))
    db.commit(); db.close()

def launch(udid): sh('xcrun','simctl','launch',udid,BID)
def replay(udid, steps, out=None, tail=1.0):
    ready = R/f'ready-{udid[:4]}'; ready.unlink(missing_ok=True); sf = R/f'steps-{udid[:4]}.json'; sf.write_text(json.dumps(steps))
    run = next((R/'dd/Build/Products').glob('*.xctestrun'))
    env = dict(os.environ, TEST_RUNNER_STEPS=str(sf), TEST_RUNNER_READY=str(ready))
    rec = None
    t = subprocess.Popen(['xcodebuild','test-without-building','-xctestrun',str(run),'-destination',f'id={udid}'], env=env, stdout=open(R/f'xct-{udid[:4]}.log','w'), stderr=subprocess.STDOUT)
    if out:
        time.sleep(3); pathlib.Path(out).unlink(missing_ok=True)
        rec = subprocess.Popen(['xcrun','simctl','io',udid,'recordVideo','--codec=h264','--force',str(out)], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    while not pathlib.Path(str(ready)+'.log').exists() and t.poll() is None: time.sleep(.1)
    if pathlib.Path(str(ready)+'.log').exists(): time.sleep(tail)
    if rec: rec.send_signal(signal.SIGINT); rec.wait()
    t.wait(); L = pathlib.Path(str(ready)+'.log'); print(L.read_text() if L.exists() else open(R/f'xct-{udid[:4]}.log').read()[-1500:]); L.unlink(missing_ok=True)
