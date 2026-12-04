// Prints statistics for fixed inputs; compare with the R commands at the bottom of this file. Needs: npm i jstat
global.jStat=require('jstat');
const CA=require('../js/stats.js');
const a=[1.1,2.3,3.5,4.2,5.9,6.1,7.7],b=[2.0,8.4,9.1,10.3,11.6,4.4];
const c=[1,2,2,3,4,5,5,6],d=[3,4,4,6,7,8,9,9,10];
console.log(JSON.stringify([CA.mannWhitney(a,b),CA.mannWhitney(c,d),CA.kruskal([a,b,c]),CA.welch(a,b)]));
const big1=Array.from({length:40},(_,i)=>Math.sin(i)*10+i/3), big2=Array.from({length:45},(_,i)=>Math.cos(i*1.3)*10+i/2.5);
console.log(CA.mannWhitney(big1,big2).p);
const x=Array.from({length:30},(_,i)=>i), y=x.map(v=>Math.sin(v/4)*5+v*0.2+((v*7919)%13)/6);
const l=CA.loess(x,y,0.75,7); console.log(l.x.map(v=>+v.toFixed(3)).join(' '), '\n', l.y.map(v=>+v.toFixed(5)).join(' '));
console.log(y.map(v=>+v.toFixed(6)).join(','));
/* Expected (R 4.x):
   wilcox.test(a,b): W=9 p=0.1013986 ; wilcox.test(c,d): W=12 p=0.02297422
   kruskal.test(list(a,b,c)): H=4.948813 p=0.08421294 ; t.test(a,b): t=-1.858943 df=8.182366 p=0.09926749
   large-sample wilcox p=0.2631137 ; loess(y~x, span=.75, surface='direct') at 7 points:
   0.66522 6.11536 6.02258 1.69680 0.29560 4.02998 11.60722 */
