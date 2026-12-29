#!/bin/bash
# Makes static/demo/intro.mp4 from the chicken video: the cook for the problem, the pan in landscape three times, then the finished chicken,
# with the original Hindi voice, the English and Odia voices, and the music.
set -eu
cd "$(dirname "$0")/../src/main/resources/static/demo"
ffmpeg=${FFMPEG:-ffmpeg}
music=$(mktemp -d)/music.wav
python3 ../../../../../tools/make_intro_music.py "$music"
crop='crop=1080:608:0:760,scale=1600:900:flags=lanczos,setsar=1,fps=30'
face='crop=1080:1215:0:40,scale=800:900:flags=lanczos,pad=1600:900:800:0:color=0x161817,setsar=1,fps=30' # on the right, next to the words
"$ffmpeg" -hide_banner -loglevel error -y -i chicken.mp4 -i intro-show.m4a -i "$music" -filter_complex "
[0:v]split=5[p][a][b][c][d];
[p]trim=8.1:13.7,setpts=(PTS-STARTPTS)*1.1072,$face,trim=0:6.2,setpts=PTS-STARTPTS[v0];
[a]trim=14.97:18.85,setpts=(PTS-STARTPTS)*1.224,$crop[v1];
[b]trim=14.97:18.67,setpts=PTS-STARTPTS,$crop[v2];
[c]trim=14.97:18.22,setpts=PTS-STARTPTS,$crop[v3];
[d]trim=18.22:21.3,setpts=(PTS-STARTPTS)*1.46,$crop[v4];
[v0][v1][v2][v3][v4]concat=n=5,tpad=stop_mode=clone:stop_duration=22,trim=0:43.2[v];
[0:a]atrim=14.86:18.9,asetpts=PTS-STARTPTS,aresample=48000,aformat=channel_layouts=stereo,afade=t=in:d=0.08,afade=t=out:st=3.8:d=0.24,volume=0.85,adelay=6850:all=1[h];
[1:a]aresample=48000,aformat=channel_layouts=stereo[clones];
[2:a]aresample=48000,lowpass=f=5200,aecho=0.8:0.7:90|170:0.22|0.14,volume=1.5[m];
[h][clones][m]amix=inputs=3:normalize=0:duration=longest,alimiter=limit=0.89,atrim=0:43.2,afade=t=out:st=41.2:d=2[s]
" -map '[v]' -map '[s]' -c:v libx264 -preset medium -crf 27 -pix_fmt yuv420p -g 30 -c:a aac -b:a 160k -movflags +faststart intro.mp4
