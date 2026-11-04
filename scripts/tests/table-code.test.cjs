const test=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
function setup(api) {
  let page;const files=new Map(),toasts=[];
  const wx={env:{USER_DATA_PATH:'/test'},getFileSystemManager:()=>({
    writeFile:o=>{files.set(o.filePath,o.data);o.success();},
    unlink:o=>{files.delete(o.filePath);}
  }),showToast:o=>toasts.push(o.title),previewImage:o=>{wx.preview=o;},
  saveImageToPhotosAlbum:o=>{wx.save=o;}};
  vm.runInNewContext(fs.readFileSync(path.resolve(__dirname,'../../miniapp/pages/merchant-tables/index.js'),'utf8'),{
    Page:p=>page=p,require:n=>n==='../../utils/table'?api:{},wx,console
  });
  page.data={...page.data};page.setData=v=>Object.assign(page.data,v);
  return {page,wx,files,toasts};
}
const flush=()=>new Promise(r=>setImmediate(r));
test('餐桌码生成后可预览保存，关闭后清理临时图片',async()=>{
  let calls=0;
  const r=setup({generateCode:async id=>{calls++;assert.equal(id,7);return {imageBase64:'png',tableCode:'A01',version:'release'};}});
  r.page.showCode({currentTarget:{dataset:{id:7}}});
  r.page.showCode({currentTarget:{dataset:{id:7}}});
  await flush();assert.equal(calls,1);assert.equal(r.page.data.codeVisible,true);
  r.page.previewCode();assert.equal(r.wx.preview.current,r.page.data.codeFile);
  r.page.saveCode();assert.equal(r.wx.save.filePath,r.page.data.codeFile);
  r.wx.save.success();r.wx.save.complete();assert.equal(r.toasts[0],'已保存到相册');
  r.page.closeCode();assert.equal(r.files.size,0);assert.equal(r.page.data.codeVisible,false);
});
test('离开后迟到的生成响应不会重新弹窗或留下图片',async()=>{
  let resolve;const r=setup({generateCode:()=>new Promise(r=>resolve=r)});
  r.page.showCode({currentTarget:{dataset:{id:7}}});r.page.onUnload();
  resolve({imageBase64:'png'});await flush();
  assert.equal(r.page.data.codeVisible,false);assert.equal(r.files.size,0);
});
test('生成失败显示提示且解除按钮等待',async()=>{
  const r=setup({generateCode:async()=>{throw new Error('尚未配置微信密钥');}});
  r.page.showCode({currentTarget:{dataset:{id:7}}});await flush();
  assert.equal(r.toasts[0],'尚未配置微信密钥');assert.equal(r.page.data.codeLoadingId,null);
});
