const network=require('./request');
// 保留带业务名称的文件供用户转交打印；原始临时下载始终清理。
function open(file,isCurrent){
  let target;
  return Promise.resolve().then(()=>{
    if(!isCurrent())return;
    if(!file.fileName || !/^堂食核对单_[^\\/:*?"<>|\x00-\x1f]{1,150}\.xlsx$/.test(file.fileName))throw new Error('核对单文件名无效');
    const fs=wx.getFileSystemManager(),dir=wx.env.USER_DATA_PATH+'/dining-reviews';target=dir+'/'+file.fileName;
    return new Promise((resolve,reject)=>{
      const copy=()=>fs.copyFile({srcPath:file.filePath,destPath:target,success:resolve,fail:reject});
      fs.access({path:dir,success:copy,fail:()=>fs.mkdir({dirPath:dir,recursive:true,success:copy,fail:reject})});
    }).then(()=>{
      if(!isCurrent()){network.removeTemporaryFile(target);return;}
      return new Promise((resolve,reject)=>wx.openDocument({filePath:target,fileType:'xlsx',showMenu:true,success:resolve,fail:reject}));
    });
  }).finally(()=>network.removeTemporaryFile(file.filePath));
}
module.exports={open};
