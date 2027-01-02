import test from 'node:test';
import assert from 'node:assert/strict';
import { createAssistantHandler, createAssistantServer, parseExpression, contextualInput } from './server.mjs';

const token = 'a'.repeat(48);

test('Grok answers and Fish Audio speaks through the authenticated server', async () => {
  const calls = [];
  const upstream = async (url, options) => {
    calls.push({url, options});
    if (url.includes('fish.audio')) return new Response(Buffer.from([0x49, 0x44, 0x33, 0x00]), {
      headers:{'content-type':'audio/mpeg'}
    });
    return Response.json({output:[{type:'message',content:[{type:'output_text',text:'Olá, posso ajudar.'}]}]});
  };
  const server = createAssistantServer({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test',
    FISH_API_KEY:'fish-test', FISH_VOICE_ID:'voice12345678'}, upstream);
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const base = `http://127.0.0.1:${server.address().port}`;
  try {
    const headers = {'authorization':`Bearer ${token}`, 'content-type':'application/json'};
    const denied = await fetch(`${base}/ask`, {method:'POST', headers:{'content-type':'application/json'}, body:'{}'});
    assert.equal(denied.status, 401);
    assert.equal(calls.length, 0);
    const answer = await fetch(`${base}/ask`, {method:'POST', headers, body:JSON.stringify({question:'Olá?'})});
    assert.equal(answer.status, 200);
    assert.deepEqual(await answer.json(), {answer:'Olá, posso ajudar.'});
    assert.equal(calls[0].url, 'https://api.grok.com/v1/responses');
    assert.equal(JSON.parse(calls[0].options.body).store, false);
    const speech = await fetch(`${base}/speak`, {method:'POST', headers, body:JSON.stringify({text:'Olá, posso ajudar.'})});
    assert.equal(speech.status, 200);
    assert.equal(speech.headers.get('content-type'), 'audio/mpeg');
    assert.deepEqual(Buffer.from(await speech.arrayBuffer()), Buffer.from([0x49, 0x44, 0x33, 0x00]));
    assert.equal(calls[1].url, 'https://api.fish.audio/v1/tts');
    assert.equal(calls[1].options.headers.model, 's3-pro');
    assert.equal(JSON.parse(calls[1].options.body).reference_id, 'voice12345678');
  } finally { await new Promise(resolve => server.close(resolve)); }
});

test('Fish Audio remains unavailable until configured', async () => {
  const server = createAssistantServer({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test'},
    () => { throw new Error('Unexpected upstream request'); });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  try {
    const response = await fetch(`http://127.0.0.1:${server.address().port}/speak`, {
      method:'POST', headers:{authorization:`Bearer ${token}`, 'content-type':'application/json'},
      body:JSON.stringify({text:'Oi'})
    });
    assert.equal(response.status, 503);
  } finally { await new Promise(resolve => server.close(resolve)); }
});

test('existing OpenAI configuration still selects Responses API', async () => {
  let calledUrl;
  const server = createAssistantServer({COSMODEX_ACCESS_TOKEN:token, AI_PROVIDER:'openai',
    OPENAI_API_KEY:'openai-test', OPENAI_MODEL:'test-model'}, async url => {
    calledUrl = url;
    return Response.json({output:[{type:'message',content:[{type:'output_text',text:'Resposta'}]}]});
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  try {
    const response = await fetch(`http://127.0.0.1:${server.address().port}/ask`, {
      method:'POST', headers:{authorization:`Bearer ${token}`, 'content-type':'application/json'},
      body:JSON.stringify({question:'Teste'})
    });
    assert.equal(response.status, 200);
    assert.equal(calledUrl, 'https://api.openai.com/v1/responses');
  } finally { await new Promise(resolve => server.close(resolve)); }
});

test('Vercel-style Node handler accepts a parsed body on /api/ask', async () => {
  let result;
  const handler = createAssistantHandler({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test'},
    async () => Response.json({output:[{type:'message',content:[{type:'output_text',text:'Funciona'}]}]}));
  const req = {method:'POST', url:'/api/ask', body:{question:'Teste'}, headers:{
    authorization:`Bearer ${token}`, 'content-type':'application/json'
  }};
  const res = {
    writeHead(status, headers) { result = {status, headers}; },
    end(data) { result.body = JSON.parse(data); }
  };
  await handler(req, res);
  assert.equal(result.status, 200);
  assert.deepEqual(result.body, {answer:'Funciona'});
});

test('speech above the Vercel response limit is rejected', async () => {
  const handler = createAssistantHandler({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test',
    FISH_API_KEY:'fish-test'}, async () => new Response(Buffer.alloc(4 * 1024 * 1024 + 1), {
      headers:{'content-type':'audio/mpeg'}
    }));
  let result;
  await handler({method:'POST', url:'/api/speak', body:{text:'Olá'}, headers:{
    authorization:`Bearer ${token}`, 'content-type':'application/json'
  }}, {
    writeHead(status) { result = {status}; },
    end(data) { result.body = JSON.parse(data); }
  });
  assert.equal(result.status, 502);
  assert.deepEqual(result.body, {error:'speech response too large'});
});

test('speech provider failure exposes only the upstream status', async () => {
  const handler = createAssistantHandler({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test',
    FISH_API_KEY:'fish-test'}, async () => new Response('private provider details', {status:402}));
  let result;
  await handler({method:'POST', url:'/api/speak', body:{text:'Olá'}, headers:{
    authorization:`Bearer ${token}`, 'content-type':'application/json'
  }}, {
    writeHead(status) { result = {status}; },
    end(data) { result.body = JSON.parse(data); }
  });
  assert.equal(result.status, 502);
  assert.deepEqual(result.body, {error:'speech provider unavailable', providerStatus:402});
});


test('official Minerva voice is selected when no override is configured', async () => {
  let voice;
  const handler = createAssistantHandler({COSMODEX_ACCESS_TOKEN:token, XAI_API_KEY:'xai-test', FISH_API_KEY:'fish-test'}, async (url, options) => {
    voice = JSON.parse(options.body).reference_id;
    return new Response(Buffer.from([0x49,0x44,0x33,0]), {headers:{'content-type':'audio/mpeg'}});
  });
  let status;
  await handler({method:'POST',url:'/api/speak',body:{text:'Olá'},headers:{authorization:`Bearer ${token}`,'content-type':'application/json'}},{writeHead(s){status=s;},end(){}});
  assert.equal(status,200);
  assert.equal(voice,'ea3bf7f7c7af4b59be4715013e1c4428');
});


test('expressions are allowlisted and plain responses remain compatible',()=>{
  assert.deepEqual(parseExpression('{"answer":"Oi!","expression":"happy"}'),{answer:'Oi!',expression:'happy'});
  assert.deepEqual(parseExpression('{"answer":"Oi!","expression":"execute_shell"}'),{answer:'Oi!',expression:'neutral'});
  assert.deepEqual(parseExpression('Oi!'),{answer:'Oi!',expression:'neutral'});
});
test('expressive client requests receive validated speech and expression',async()=>{
  let result;
  const handler=createAssistantHandler({COSMODEX_ACCESS_TOKEN:token,XAI_API_KEY:'test'},async()=>Response.json({output:[{type:'message',content:[{type:'output_text',text:'{"answer":"Olá!","expression":"greeting"}'}]}]}));
  await handler({method:'POST',url:'/api/ask',body:{question:'Oi',expressive:true},headers:{authorization:`Bearer ${token}`,'content-type':'application/json'}},{writeHead(status){result={status}},end(body){result.body=JSON.parse(body)}});
  assert.deepEqual(result,{status:200,body:{answer:'Olá!',expression:'greeting'}});
});

test('conversation history is bounded and malformed items are ignored',()=>{
  const input=JSON.parse(contextualInput('Atual',[{question:'antiga',answer:'antiga'},{question:'q',answer:'a'.repeat(900)},null,{question:'última',answer:'ok'}]));
  assert.equal(input.current_question,'Atual');assert.equal(input.prior_conversation.length,2);assert.equal(input.prior_conversation[0].answer.length,400);
});

test('spatial metadata is allowlisted and excludes app names and screenshots',()=>{
  const result=JSON.parse(contextualInput('Onde estou?',[],{environment:'beach',monitors:2,cinema:false,media:true,app:'private',screenshot:'secret'}));
  assert.deepEqual(result.spatial_context,{environment:'beach',monitors:2,cinema:false,media:true});
  assert.equal(contextualInput('Olá',[],{environment:'camera',monitors:0,cinema:false,media:false}),'Olá');
});
