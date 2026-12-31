import test from 'node:test';
import assert from 'node:assert/strict';
import {buildInput} from './context.mjs';
test('single query stays compatible',()=>assert.equal(buildInput('ola'),'ola'));
test('history becomes user and assistant messages',()=>assert.deepEqual(buildInput('e depois?',[{question:'ola',answer:'oi'}]),[{role:'user',content:'ola'},{role:'assistant',content:'oi'},{role:'user',content:'e depois?'}]));
test('reject malformed or oversized history',()=>{
  assert.throws(()=>buildInput('ola',[{role:'system',content:'bad'}]));
  assert.throws(()=>buildInput('ola',Array(3).fill({question:'x',answer:'y'})));
  assert.throws(()=>buildInput('ola',[{question:'x',answer:'y'.repeat(1501)}]));
});
