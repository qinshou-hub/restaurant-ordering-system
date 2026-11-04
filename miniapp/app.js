/** 启动入口：解析扫码参数，保存餐桌上下文；入口参数不授予角色权限。 */
const logger = require('./utils/logger');

const ENTRY_CONTEXT_KEY = 'entryContext';

App({
  globalData: {
    entryContext: null
  },

  /**
   * 小程序首次启动。
   */
  onLaunch: function (options) {
    this.captureEntryContext(options, 'launch');
  },

  /**
   * 小程序从后台重新进入前台。
   *
   * 后续顾客再次扫描其他餐桌二维码时，
   * 也可能从这里取得新的入口参数。
   */
  onShow: function (options) {
    this.captureEntryContext(options, 'show');
  },

  /**
   * 保存启动入口信息。
   *
   * 当前支持：
   * tableCode=A05
   * table=A05
   * entry=merchant
   * scene=tableCode%3DA05
   */
  captureEntryContext: function (options, source) {
    const safeOptions = options || {};
    const query = safeOptions.query || {};

    const rawCustomScene = query.scene || '';

    const customScene = safeDecodeURIComponent(rawCustomScene);

    const sceneParams = parseSceneParams(customScene);

    /*
     * onShow 时若没有任何新的业务参数，
     * 不覆盖之前已保存的扫码参数。
     */
    const hasBusinessEntry =
      Boolean(query.tableCode) ||
      Boolean(query.table) ||
      Boolean(query.entry) ||
      Boolean(query.restaurantId) ||
      Boolean(rawCustomScene);

    if (source === 'show' && !hasBusinessEntry) {
      return;
    }

    const restaurantId=Number(query.restaurantId || sceneParams.restaurantId);
    if(Number.isSafeInteger(restaurantId) && restaurantId>0)
      require('./utils/restaurant').select({id:restaurantId});
    const entryContext = {
      restaurantId: Number.isSafeInteger(restaurantId) && restaurantId>0 ? restaurantId : null,
      source: source,

      /*
       * 微信本身的进入场景值，
       * 例如扫码、搜索、最近使用等。
       */
      launchScene: safeOptions.scene || null,

      /*
       * 自定义小程序码参数。
       */
      customScene: customScene,

      /*
       * 业务入口。
       *
       * merchant 只能表示入口类型，
       * 不能授予商家权限。
       */
      entry: query.entry || sceneParams.entry || '',

      /*
       * 餐桌号。
       */
      tableCode: query.tableCode || query.table || sceneParams.tableCode || sceneParams.table || '',

      capturedAt: Date.now()
    };

    this.globalData.entryContext = entryContext;

    wx.setStorageSync(ENTRY_CONTEXT_KEY, entryContext);

    if(entryContext.restaurantId && entryContext.tableCode) {
      try { require('./utils/table-scan').remember(entryContext); }
      catch(error) { logger.warn('[餐桌入口无效]',error.message); return; }
      // 冷启动交由登录后的角色路由；热启动则打开入桌页。
      const pages=typeof getCurrentPages==='function'?getCurrentPages():[];
      const last=pages[pages.length-1];
      const user=wx.getStorageSync('user');
      if(source==='show' && last && last.route!=='pages/index/index' && last.route!=='pages/dining/index'
          && user && Number(user.role)===0) wx.navigateTo({url:'/pages/dining/index'});
    }

    logger.log('[小程序启动参数]', entryContext);
  }
});

/**
 * 安全解码二维码参数。
 */
function safeDecodeURIComponent(value) {
  const text = String(value || '');

  if (!text) {
    return '';
  }

  try {
    return decodeURIComponent(text);
  } catch (error) {
    logger.warn('[启动参数解码失败]', error);

    return text;
  }
}

/**
 * 将 scene 字符串转换成对象。
 *
 * 支持：
 * tableCode=A05
 * table=A05&entry=customer
 * table_A05
 */
function parseSceneParams(sceneText) {
  const result = {};
  const text = String(sceneText || '').trim();

  if (!text) {
    return result;
  }

  if (text.indexOf('table_') === 0) {
    result.tableCode = text.substring('table_'.length);

    return result;
  }

  text.split('&').forEach(function (part) {
    const separatorIndex = part.indexOf('=');

    if (separatorIndex <= 0) {
      return;
    }

    const key = safeDecodeURIComponent(part.substring(0, separatorIndex));

    const value = safeDecodeURIComponent(part.substring(separatorIndex + 1));

    // 二维码只接受已定义的入口字段，避免外部参数修改对象原型或注入无关状态。
    if (['tableCode', 'table', 'entry', 'restaurantId'].indexOf(key) >= 0) {
      result[key] = value;
    }
  });

  return result;
}
