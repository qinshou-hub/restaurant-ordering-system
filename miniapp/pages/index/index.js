const auth =
  require('../../utils/auth');

const config =
  require('../../config');

const roleRouter =
  require('../../utils/role-router');

Page({
  data: {
    loading: false,

    devMode:
      config.DEV_MODE,

    envVersion:
      config.ENV_VERSION,

    /*
     * 是否显示开发测试面板。
     */
    showDevPanel: false,

    errorMessage: '',
    message: '正在初始化……',

    tokenStatus: '未保存',

    user: null,

    entryContext: {
      entry: '',
      tableCode: '',
      customScene: ''
    }
  },

  /**
   * 启动路由页加载。
   */
  onLoad: function (options) {
    const safeOptions = options || {};

    this.refreshLocalState();

    /*
     * 开发工具中使用：
     * pages/index/index?dev=1
     *
     * 可以强制停留在开发测试面板，
     * 不执行自动跳转。
     */
    const forceDevPanel =
      config.DEV_MODE &&
      String(safeOptions.dev) === '1';

    if (forceDevPanel) {
      this.setData({
        showDevPanel: true,
        message:
          '已进入开发模式测试面板'
      });

      this.loadCurrentUserForPanel();

      return;
    }

    this.startBootstrap();
  },

  /**
   * 正常启动流程。
   */
  startBootstrap: function () {
    const that = this;

    that.setData({
      loading: true,
      showDevPanel: false,
      errorMessage: '',
      message:
        '正在检查登录状态和用户角色……'
    });

    auth
      .ensureLogin()
      .then(function (user) {
        console.log(
          '[启动登录验证成功]',
          '用户ID=' + String(user && user.id || ''),
          '角色=' + String(user && user.role || '')
        );

        that.setData({
          user: user,
          message:
            '身份验证成功，正在进入对应页面……'
        });

        return roleRouter
          .routeByUser(user);
      })
      .catch(function (error) {
        console.error(
          '[启动流程停止]',
          summarizeError(error)
        );

        /*
         * 开发模式没有Token：
         * 显示模拟登录面板。
         */
        if (
          config.DEV_MODE &&
          error &&
          error.code ===
          'DEV_LOGIN_REQUIRED'
        ) {
          that.refreshLocalState();

          that.setData({
            loading: false,
            showDevPanel: true,
            errorMessage: '',
            message:
              '请选择开发测试身份'
          });

          return;
        }

        const message =
          error && error.message
            ? error.message
            : '小程序启动失败';

        that.setData({
          loading: false,
          showDevPanel:
            config.DEV_MODE,
          errorMessage: message,
          message: message
        });
      });
  },

  /**
   * 顾客模拟登录并自动跳转。
   */
  startCustomerLogin: function () {
    this.runMockLogin(
      auth.mockCustomerLogin,
      '顾客'
    );
  },

  /**
   * 商家模拟登录并自动跳转。
   */
  startMerchantLogin: function () {
    this.runMockLogin(
      auth.mockMerchantLogin,
      '商家'
    );
  },

  /**
 * 使用测试号进行真实微信登录。
 */
  startWechatLogin: function () {
    const that = this;

    if (that.data.loading) {
      return;
    }

    that.setData({
      loading: true,
      errorMessage: '',
      message: '正在获取微信登录凭证……',
      user: null
    });

    auth
      .wxLogin()
      .then(function () {
        console.log(
          '[真实微信登录成功]'
        );

        that.refreshLocalState();

        that.setData({
          message:
            '微信登录成功，正在验证用户身份……'
        });

        return auth.getCurrentUser();
      })
      .then(function (user) {
        console.log(
          '[真实微信身份验证成功]',
          '用户ID=' + String(user && user.id || ''),
          '角色=' + String(user && user.role || '')
        );

        that.setData({
          user: user,
          message:
            '身份验证成功，正在自动进入……'
        });

        return roleRouter.routeByUser(user);
      })
      .catch(function (error) {
        console.error(
          '[真实微信登录失败]',
          summarizeError(error)
        );

        const message =
          error && error.message
            ? error.message
            : '真实微信登录失败';

        that.refreshLocalState();

        that.setData({
          loading: false,
          errorMessage: message,
          message: message,
          user: null
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 4000
        });
      });
  },

  /**
   * 执行指定模拟登录。
   */
  runMockLogin: function (
    loginFunction,
    roleLabel
  ) {
    const that = this;

    if (!config.DEV_MODE) {
      wx.showToast({
        title: '正式模式禁止模拟登录',
        icon: 'none'
      });

      return;
    }

    that.setData({
      loading: true,
      errorMessage: '',
      message:
        '正在进行' +
        roleLabel +
        '模拟登录……',
      user: null
    });

    loginFunction()
      .then(function () {
        console.log(
          '[' +
          roleLabel +
          '模拟登录成功]'
        );

        that.refreshLocalState();

        that.setData({
          message:
            '登录成功，正在读取后端角色……'
        });

        /*
         * 不直接相信前端选择的身份，
         * 必须重新调用 /api/users/me。
         */
        return auth.getCurrentUser();
      })
      .then(function (user) {
        that.setData({
          user: user,
          message:
            '身份验证成功，正在自动进入……'
        });

        return roleRouter
          .routeByUser(user);
      })
      .catch(function (error) {
        console.error(
          '[' +
          roleLabel +
          '登录失败]',
          summarizeError(error)
        );

        const message =
          error && error.message
            ? error.message
            : roleLabel +
            '登录失败';

        that.refreshLocalState();

        that.setData({
          loading: false,
          errorMessage: message,
          message: message,
          user: null
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 开发面板中只验证当前Token，
   * 不自动跳转。
   */
  verifyCurrentUser: function () {
    const that = this;

    if (!auth.getToken()) {
      wx.showToast({
        title: '当前没有Token',
        icon: 'none'
      });

      return;
    }

    that.setData({
      loading: true,
      errorMessage: '',
      message:
        '正在验证当前Token……'
    });

    auth
      .getCurrentUser()
      .then(function (user) {
        that.refreshLocalState();

        that.setData({
          loading: false,
          user: user,
          message:
            '当前Token有效'
        });

        wx.showToast({
          title: 'Token有效',
          icon: 'success'
        });
      })
      .catch(function (error) {
        const message =
          error && error.message
            ? error.message
            : 'Token验证失败';

        auth.clearLogin();

        that.refreshLocalState();

        that.setData({
          loading: false,
          user: null,
          errorMessage: message,
          message: message
        });

        wx.showToast({
          title: message,
          icon: 'none'
        });
      });
  },

  /**
   * 使用当前Token自动识别角色并进入。
   */
  enterByCurrentRole: function () {
    const that = this;

    if (!auth.getToken()) {
      wx.showToast({
        title: '当前没有Token',
        icon: 'none'
      });

      return;
    }

    that.setData({
      loading: true,
      errorMessage: '',
      message:
        '正在识别当前用户角色……'
    });

    auth
      .getCurrentUser()
      .then(function (user) {
        that.setData({
          user: user,
          message:
            '角色识别成功，正在进入……'
        });

        return roleRouter
          .routeByUser(user);
      })
      .catch(function (error) {
        const message =
          error && error.message
            ? error.message
            : '角色识别失败';

        that.setData({
          loading: false,
          errorMessage: message,
          message: message
        });

        wx.showToast({
          title: message,
          icon: 'none'
        });
      });
  },

  /**
   * 清除本地登录状态。
   */
  clearToken: function () {
    auth.clearLogin();

    this.refreshLocalState();

    this.setData({
      loading: false,
      user: null,
      errorMessage: '',
      message:
        '本地登录状态已清除'
    });

    wx.showToast({
      title: '登录状态已清除',
      icon: 'success'
    });
  },

  /**
   * 启动失败后重试。
   */
  retryBootstrap: function () {
    this.startBootstrap();
  },

  /**
   * 强制显示开发测试面板。
   */
  showDeveloperPanel: function () {
    if (!config.DEV_MODE) {
      return;
    }

    this.refreshLocalState();

    this.setData({
      loading: false,
      showDevPanel: true,
      errorMessage: '',
      message:
        '已打开开发测试面板'
    });

    this.loadCurrentUserForPanel();
  },

  /**
   * 开发面板加载当前用户，
   * 不自动跳转。
   */
  loadCurrentUserForPanel: function () {
    const that = this;

    if (!auth.getToken()) {
      return;
    }

    auth
      .getCurrentUser()
      .then(function (user) {
        that.refreshLocalState();

        that.setData({
          user: user,
          message:
            '已读取当前Token用户'
        });
      })
      .catch(function () {
        auth.clearLogin();

        that.refreshLocalState();

        that.setData({
          user: null,
          message:
            '原Token已失效，请重新登录'
        });
      });
  },

  /**
   * 更新本地状态显示。
   */
  refreshLocalState: function () {
    const token = auth.getToken();

    const entryContext =
      wx.getStorageSync(
        'entryContext'
      ) || {
        entry: '',
        tableCode: '',
        customScene: ''
      };

    this.setData({
      tokenStatus:
        token
          ? '已保存（内容已隐藏）'
          : '未保存',

      entryContext: entryContext
    });
  }
});

/**
 * 控制台只输出排障所需的非敏感错误摘要。
 */
function summarizeError(error) {
  if (!error) {
    return '未知错误';
  }

  const parts = [];

  if (error.code) {
    parts.push('code=' + String(error.code));
  }

  if (error.statusCode) {
    parts.push('HTTP=' + String(error.statusCode));
  }

  if (error.message) {
    parts.push('message=' + String(error.message));
  }

  return parts.length
    ? parts.join(', ')
    : '请求失败';
}
