import { readFileSync, writeFileSync } from 'node:fs';

const path = new URL('../app/src/main/assets/minerva_v9/preview.html', import.meta.url);
const manifest = JSON.parse(readFileSync(new URL('../app/src/main/assets/minerva_v9/extended/manifest.json', import.meta.url), 'utf8'));
let html = readFileSync(path, 'utf8');
function replaceOnce(before, after) {
  if (!html.includes(before)) throw new Error(`Preview layout changed: ${before.slice(0, 70)}`);
  html = html.replace(before, after);
}
replaceOnce('const atlasSources=', `const extendedClips=${JSON.stringify(manifest.clips)};\nfor(const [id,c] of Object.entries(extendedClips))clips[id]={...c,mode:'once',kind:'full',fps:4};\nfor(const category of ['Danças HD','Gestos HD']){const group=document.createElement('optgroup');group.label=category;for(const [id,c] of Object.entries(extendedClips))if(c.category===category)group.append(new Option(c.name,id));$('clip').add(group)}\nconst atlasSources=`);
replaceOnce('activeAtlas=null,idleAtlas=null', 'activeAtlas=null,activeAtlases=null,idleAtlas=null');
replaceOnce("function setFrame(key,n){const im=key==='idle'?idleAtlas:activeAtlas;const id=key+':'+n;if(!im||lastFrame===id)return;lastFrame=id;frameIndex=n;sp.clearRect(0,0,320,368);sp.drawImage(im,n%4*320,Math.floor(n/4)*368,320,368,0,0,320,368);updateTex(spriteTex,spriteCanvas)}",
  "function setFrame(key,n){const extended=!!extendedClips[key],im=extended?activeAtlases?.[Math.floor(n/8)]:key==='idle'?idleAtlas:activeAtlas;const id=key+':'+n;if(!im||lastFrame===id)return;lastFrame=id;frameIndex=n;sp.clearRect(0,0,320,368);sp.drawImage(im,n%4*(extended?640:320),Math.floor(n%8/4)*(extended?736:368),extended?640:320,extended?736:368,0,0,320,368);updateTex(spriteTex,spriteCanvas)}");
replaceOnce('afterWalk=null;activeAtlas=null;idleElapsed=0', 'afterWalk=null;activeAtlas=null;activeAtlases=null;idleElapsed=0');
replaceOnce("try{const im=await atlas(key);if(id!==requestId)return false;activeAtlas=im;loading=false;clip=key;",
  "try{const pages=extendedClips[key]?await Promise.all(Array.from({length:Math.ceil(extendedClips[key].timing.length/8)},(_,page)=>{atlasSources[key+'/'+page]='extended/'+key+'/'+page+'.webp';return atlas(key+'/'+page)})):null;const im=pages?pages[0]:await atlas(key);if(id!==requestId)return false;activeAtlas=im;activeAtlases=pages;loading=false;clip=key;");
replaceOnce(" if(c.mode==='poses'){setFrame(clip,Number($('pose').value));return}",
  " if(c.timing){let remaining=elapsed,index=0,total=c.timing.reduce((a,b)=>a+b,0);if(elapsed>=total){idle();return}while(index<c.timing.length-1&&remaining>=c.timing[index])remaining-=c.timing[index++];setFrame(clip,index);return}\n if(c.mode==='poses'){setFrame(clip,Number($('pose').value));return}");
writeFileSync(path, html);
