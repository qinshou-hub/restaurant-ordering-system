// 只做一次前台定位；不缓存、记录或持续追踪顾客经纬度。
function privacy(){
  return new Promise((resolve,reject)=>{
    if(typeof wx.requirePrivacyAuthorize!=='function'){reject(new Error('微信版本暂不支持隐私授权，请升级微信或联系店员代点'));return;}
    wx.requirePrivacyAuthorize({success:resolve,fail:()=>reject(new Error('未同意位置使用说明，可联系店员代点'))});
  });
}
function current(){
  return privacy().then(()=>new Promise((resolve,reject)=>{
    if(typeof wx.getLocation!=='function'){reject(new Error('当前设备无法定位，请使用手机或联系店员代点'));return;}
    let finished=false;
    const timer=setTimeout(()=>{if(!finished){finished=true;reject(new Error('定位超时，请移至信号较好处重试或联系店员代点'));}},15000);
    const fail=()=>{if(finished)return;finished=true;clearTimeout(timer);reject(new Error('无法取得位置，请开启系统定位和微信精确位置权限，或联系店员代点'));};
    try{wx.getLocation({type:'gcj02',isHighAccuracy:true,highAccuracyExpireTime:5000,
      success:r=>{if(finished)return;finished=true;clearTimeout(timer);
        if(!Number.isFinite(r.latitude)||!Number.isFinite(r.longitude)||!Number.isFinite(r.accuracy)||r.accuracy<=0||r.accuracy>80){reject(new Error('定位精度不足，请开启精确位置后重试或联系店员代点'));return;}
        resolve({latitude:r.latitude,longitude:r.longitude,accuracy:r.accuracy});},fail});}catch(e){fail();}
  }));
}
module.exports={current,privacy};
