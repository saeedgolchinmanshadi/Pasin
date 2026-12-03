"""Generate original, offline Pasin alarm sounds (no third-party recordings or melodies)."""
import math, random, wave, struct, tempfile, subprocess
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'app/src/main/res/raw'
RATE=24000
SECONDS=16
N=RATE*SECONDS
TAU=math.tau

def tone(data,start,length,freq,amp,kind="bell"):
    start=int(start*RATE)
    duration=int(length*RATE)
    for i in range(duration):
        t=i/RATE
        end=(duration-i)/RATE
        attack=min(1,t/.025)
        release=min(1,end/.10)
        if kind=="bell":
            y=(math.sin(TAU*freq*t)+.25*math.sin(TAU*freq*2.01*t)+.12*math.sin(TAU*freq*3.98*t))*math.exp(-t*2.9)
        elif kind=="piano":
            y=(math.sin(TAU*freq*t)+.27*math.sin(TAU*freq*2*t)+.10*math.sin(TAU*freq*3*t))*math.exp(-t*1.65)
        elif kind=="chirp":
            y=math.sin(TAU*(freq*t+420*t*t))*math.sin(math.pi*i/duration)**2
        else:
            y=.85*math.sin(TAU*freq*t)+.15*math.sin(TAU*freq*2*t)
        data[(start+i)%N]+=amp*y*attack*release

def ambience(data,kind,seed):
    rng=random.Random(seed)
    slow=0.0; mid=0.0
    for i in range(N):
        t=i/RATE; white=rng.uniform(-1,1)
        slow=.996*slow+.004*white
        mid=.90*mid+.10*white
        if kind=="rain": y=(.11*white+.28*mid)*(.78+.18*math.sin(TAU*t/4))
        elif kind=="ocean": y=(.14*mid+1.6*slow)*(.32+.68*(.5+.5*math.sin(TAU*t/8))**2)
        elif kind=="waterfall": y=.09*white+.44*mid+.6*slow
        else: y=.06*mid+.7*slow
        data[i]+=y
    if kind in ("forest","birds"):
        for j in range(24):
            at=rng.uniform(0,SECONDS)
            freq=rng.uniform(1300,2450)
            tone(data,at,.13+rng.random()*.16,freq,.17 if kind=="birds" else .11,"chirp")

def melody(data,notes,spacing,amp,kind="bell",length=1.1,offset=.18):
    for i,n in enumerate(notes):
        if n>0:tone(data,offset+i*spacing,length,440*2**((n-69)/12),amp,kind)
    # A quiet lower octave on alternating notes gives the sound a recognizable pulse.
    for i,n in enumerate(notes):
        if n>0 and i%2==0:tone(data,offset+i*spacing,length,n and 440*2**((n-81)/12),amp*.21,"piano")

def make(name):
    data=[0.0]*N
    if name=="morning":
        melody(data,[67,72,76,74,72,69,67,0,69,74,77,76,74,72,67,0],.95,.49,"bell",1.3)
    elif name=="dawn":
        melody(data,[60,67,72,76,74,72,67,0,62,69,74,77,76,74,69,0],.96,.36,"bell",1.45)
    elif name=="piano":
        melody(data,[60,64,67,71,69,67,64,0,62,65,69,72,71,69,65,0],.97,.45,"piano",1.6)
    elif name=="zen":
        melody(data,[55,62,67,0,64,62,59,0,57,64,69,0,67,64,62,0],.98,.37,"bell",2.4)
    elif name=="daydream":
        melody(data,[65,69,72,77,76,72,69,0,67,71,74,79,77,74,71,0],.97,.38,"piano",1.9)
    elif name=="fireflies":
        melody(data,[72,79,76,84,79,76,74,0,74,81,77,86,81,77,76,0],.97,.33,"bell",1.3)
    elif name in ("rain","forest","ocean","birds","waterfall"):
        ambience(data,name,120+len(name))
        melody(data,[60,67,72,0,74,72,67,0,62,69,74,0,76,74,69,0],.98,.22 if name in ("birds","forest") else .28,"bell",1.4)
    elif name=="classic":
        for start in range(0,16,2):
            for j in range(3):tone(data,start+j*.28,.20,880,.53,"pulse")
    elif name=="digital":
        for start in range(0,16,2):
            for j in range(4):tone(data,start+j*.22,.15,660 if j%2==0 else 990,.54,"pulse")
    elif name=="deep_sleep":
        for start in range(0,16,2):
            for j in range(3):tone(data,start+j*.34,.28,520+j*180,.68,"pulse")
    elif name=="bell":
        for start in range(0,16,2):
            tone(data,start,1.05,740,.74,"bell");tone(data,start+.48,.9,990,.65,"bell")
    elif name=="strong":
        for start in range(0,16,2):
            for j in range(4):tone(data,start+j*.26,.21,900 if j%2==0 else 1200,.75,"pulse")
    else: raise ValueError(name)
    # Smooth loop boundary, normalize peaks to a sensible non-clipping level.
    for i in range(int(.045*RATE)):
        f=i/(.045*RATE)
        data[i]*=f;data[-1-i]*=f
    peak=max(abs(x) for x in data)
    gain=(.83 if name in ("classic","digital","deep_sleep","bell","strong") else .74)/max(peak,.01)
    with tempfile.TemporaryDirectory() as tmp:
        path=Path(tmp)/"source.wav"
        with wave.open(str(path),"wb") as w:
            w.setnchannels(1);w.setsampwidth(2);w.setframerate(RATE)
            w.writeframes(struct.pack("<"+"h"*N,*(int(max(-1,min(1,x*gain))*32767) for x in data)))
        subprocess.run(["ffmpeg","-v","error","-y","-i",str(path),"-c:a","aac","-b:a","64k",str(OUT/f"alarm_{name}.m4a")],check=True)
    print(name,flush=True)

if __name__=="__main__":
    for name in ("morning","dawn","rain","forest","ocean","piano","zen","classic","digital","deep_sleep","birds","waterfall","daydream","fireflies","bell","strong"):
        make(name)
