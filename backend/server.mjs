import http from 'node:http';
import { timingSafeEqual } from 'node:crypto';
import { buildInput } from './context.mjs';

const token = process.env.COSMODEX_ACCESS_TOKEN;
const key = process.env.OPENAI_API_KEY;
const model = process.env.OPENAI_MODEL;
const port = Number(process.env.PORT || 8080);
if (!token || !/^[A-Za-z0-9_.-]{32,256}$/.test(token) || !key || !model) {
  throw new Error('Configure COSMODEX_ACCESS_TOKEN (32+ chars), OPENAI_API_KEY and OPENAI_MODEL.');
}
let busy = false;
let last = 0;
let day = '';
let count = 0;
function send(res, status, data) {
  res.writeHead(status, {'content-type':'application/json; charset=utf-8', 'cache-control':'no-store'});
  res.end(JSON.stringify(data));
}
function authorized(req) {
  const got = Buffer.from(req.headers.authorization || '');
  const expected = Buffer.from('Bearer ' + token);
  return got.length === expected.length && timingSafeEqual(got, expected);
}
const server = http.createServer(async (req, res) => {
  if (req.method !== 'POST' || req.url !== '/ask') return send(res,404,{error:'not found'});
  if (!authorized(req)) return send(res,401,{error:'unauthorized'});
  if (!(req.headers['content-type'] || '').startsWith('application/json')) return send(res,415,{error:'invalid content type'});
  const today = new Date().toISOString().slice(0,10);
  if (day !== today) { day=today; count=0; }
  if (busy || Date.now()-last < 3000 || count >= 50) return send(res,429,{error:'rate limit'});
  busy=true;
  try {
    let bytes=0; const chunks=[];
    for await (const chunk of req) {
      bytes += chunk.length;
      if (bytes > 32768) { res.writeHead(413); res.end(); return; }
      chunks.push(chunk);
    }
    let parsed;
    try { parsed=JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch { return send(res,400,{error:'invalid json'}); }
    let input;
    try { input=buildInput(parsed?.question, parsed?.history); } catch { return send(res,400,{error:'invalid input'}); }
    count++; last=Date.now();
    const upstream=await fetch('https://api.openai.com/v1/responses', {
      method:'POST', redirect:'error', signal:AbortSignal.timeout(35000),
      headers:{authorization:'Bearer '+key,'content-type':'application/json'},
      body:JSON.stringify({model, instructions:'Responda em português brasileiro, de forma breve, clara e útil. Você não tem acesso ao celular, não controla aplicativos e não deve afirmar que executou ações.',input, max_output_tokens:512,store:false})
    });
    if (!upstream.ok) return send(res,502,{error:'provider unavailable'});
    const data=await upstream.json();
    const answer=(data.output||[]).filter(x=>x.type==='message').flatMap(x=>x.content||[]).filter(x=>x.type==='output_text').map(x=>x.text).join('\n').trim();
    if (!answer) return send(res,502,{error:'empty response'});
    return send(res,200,{answer:answer.slice(0,2200)});
  } catch { if (!res.headersSent) send(res,502,{error:'request failed'}); else res.end(); }
  finally { busy=false; }
});
server.requestTimeout=15000;
server.headersTimeout=10000;
server.listen(port,'0.0.0.0');
