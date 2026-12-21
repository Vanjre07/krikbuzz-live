import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
import {setTimeout as wait} from 'node:timers/promises'
const require=createRequire(new URL('../../frontend/package.json',import.meta.url))
const WebSocket=require('ws')
const base=process.env.BASE_URL||'http://localhost:3000'
const initial=await (await fetch(base+'/api/matches/demo')).json()
const received=[]
const socket=new WebSocket(base.replace(/^http/,'ws')+'/ws?matchId=demo&since='+initial.seq)
await new Promise((resolve,reject)=>{socket.once('open',resolve);socket.once('error',reject)})
socket.on('message',raw=>{const e=JSON.parse(raw.toString());if(e.type==='ball')received.push(e.seq)})
try{
 await wait(10000)
 assert.ok(received.length>=2,JSON.stringify(received))
 assert.ok(received.every((seq,i)=>seq===initial.seq+i+1),JSON.stringify(received))
 const response=await fetch(base+'/api/matches/demo/ask',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({question:'What is the current score?'})})
 assert.equal(response.status,503)
 console.log('Redis outage: '+received.length+' ordered live deliveries received; rate-limited ask failed safely with 503.')
}finally{socket.close()}
