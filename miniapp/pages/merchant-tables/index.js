const staffLayout = require('../../utils/staff-layout');
/** 餐桌管理：编号维护、启停及列表刷新。 */
const logger = require('../../utils/logger');

const auth = require('../../utils/auth');

const tableApi = require('../../utils/table');

Page({
  onUnload: function () { this.closeCode(); },
  closeCode: function () {
    this._codeSeq = (this._codeSeq || 0) + 1;
    const file = this.data.codeFile;
    this.setData({codeVisible:false, codeFile:'', codeLoadingId:null, codeSaving:false});
    if(file) wx.getFileSystemManager().unlink({filePath:file, fail:function(){}});
  },
  showCode: function (event) {
    if(this.data.codeLoadingId !== null || this.data.codeVisible) return;
    const id=Number(event.currentTarget.dataset.id);
    const seq=this._codeSeq=(this._codeSeq || 0)+1;
    this.setData({codeLoadingId:id});
    tableApi.generateCode(id).then(result=>{
      if(this._codeSeq!==seq) return;
      if(!result || !result.imageBase64) throw new Error('未收到有效餐桌码');
      const file=wx.env.USER_DATA_PATH+'/table-code-'+id+'-'+Date.now()+'-'+Math.random().toString(36).slice(2)+'.png';
      return new Promise((resolve,reject)=>wx.getFileSystemManager().writeFile({
        filePath:file,data:result.imageBase64,encoding:'base64',
        success:()=>{
          if(this._codeSeq!==seq) {
            wx.getFileSystemManager().unlink({filePath:file,fail:function(){}});
          } else this.setData({codeVisible:true,codeFile:file,codeLabel:result.tableCode,codeVersion:result.version});
          resolve();
        },fail:()=>reject(new Error('餐桌码图片保存失败，请检查设备空间'))
      }));
    }).catch(error=>{
      if(this._codeSeq===seq) wx.showToast({title:error.message || '生成失败，请重试',icon:'none',duration:3500});
    }).finally(()=>{if(this._codeSeq===seq)this.setData({codeLoadingId:null});});
  },
  previewCode: function () {
    if(this.data.codeFile) wx.previewImage({current:this.data.codeFile,urls:[this.data.codeFile]});
  },
  saveCode: function () {
    if(!this.data.codeFile || this.data.codeSaving) return;
    const seq=this._codeSeq;
    this.setData({codeSaving:true});
    wx.saveImageToPhotosAlbum({filePath:this.data.codeFile,
      success:()=>{if(this._codeSeq===seq)wx.showToast({title:'已保存到相册',icon:'success'});},
      fail:error=>{
        if(this._codeSeq!==seq)return;
        const denied=/auth|deny|denied/i.test(error.errMsg || '');
        wx.showModal({title:denied?'需要相册权限':'未保存图片',
          content:denied?'请在设置中允许保存图片到相册，然后重试。':'图片保存失败或已取消，请重试。',
          showCancel:denied,confirmText:denied?'去设置':'知道了',
          success:r=>{if(denied && r.confirm && this._codeSeq===seq)wx.openSetting({});}});
      },complete:()=>{if(this._codeSeq===seq)this.setData({codeSaving:false});}
    });
  },
  onLoad: function () { staffLayout.update(this); },
  onResize: function (event) { staffLayout.resize(this, event); },
  data: {
    codeVisible:false, codeFile:'', codeLoadingId:null, codeSaving:false, codeLabel:'', codeVersion:'',
    staffUnit: 0.5,
    staffWide: false,
    staffColumns: 2,
    loading: false,
    errorMessage: '',

    // 餐桌列表
    tables: [],

    // 统计数据
    totalCount: 0,
    enabledCount: 0,
    disabledCount: 0,

    // 新增或修改表单
    formVisible: false,
    editingId: null,
    formTitle: '新增餐桌',

    formData: {
      tableCode: '',
      tableName: ''
    },

    // 表单提交状态
    submitting: false,

    // 启用、停用操作状态
    operatingId: null,
    operatingType: ''
  },

  /**
   * 每次进入页面时验证身份并加载餐桌。
   */
  onShow: function () {
    this.checkMerchantAndLoad();
  },

  /**
   * 下拉刷新。
   */
  onPullDownRefresh: function () {
    const that = this;

    tableApi
      .getManageTables()
      .then(function (tables) {
        that.handleTablesLoaded(tables);

        wx.stopPullDownRefresh();
      })
      .catch(function (error) {
        wx.stopPullDownRefresh();

        wx.showToast({
          title: error && error.message ? error.message : '刷新失败',
          icon: 'none'
        });
      });
  },

  /**
   * 验证商家身份并加载餐桌。
   */
  checkMerchantAndLoad: function () {
    const that = this;
    const token = auth.getToken();

    if (!token) {
      wx.showModal({
        title: '请先登录',
        content: '当前没有登录信息，请重新登录。',
        showCancel: false,

        success: function () {
          wx.reLaunch({
            url: '/pages/index/index'
          });
        }
      });

      return;
    }

    that.setData({
      loading: true,
      errorMessage: ''
    });

    auth
      .getMerchantUser()
      .then(function (user) {
        return tableApi.getManageTables();
      })
      .then(function (tables) {
        that.handleTablesLoaded(tables);
      })
      .catch(function (error) {
        logger.error('[餐桌列表加载失败]', error);

        const message = error && error.message ? error.message : '餐桌列表加载失败';

        that.setData({
          loading: false,
          errorMessage: message,
          tables: [],
          totalCount: 0,
          enabledCount: 0,
          disabledCount: 0
        });

        wx.showToast({
          title: message,
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 处理餐桌列表。
   */
  handleTablesLoaded: function (tables) {
    const sourceTables = Array.isArray(tables) ? tables : [];

    const normalizedTables = sourceTables.map(function (table) {
      const status = Number(table.status);

      return Object.assign({}, table, {
        status: status,
        createDateText: formatTableDate(table.createTime),

        statusName: table.statusName || (status === 1 ? '启用' : '停用')
      });
    });

    const enabledCount = normalizedTables.filter(function (table) {
      return table.status === 1;
    }).length;

    const disabledCount = normalizedTables.length - enabledCount;

    this.setData({
      loading: false,
      errorMessage: '',
      tables: normalizedTables,
      totalCount: normalizedTables.length,
      enabledCount: enabledCount,
      disabledCount: disabledCount
    });

    logger.log('[餐桌列表加载成功]', normalizedTables);
  },

  /**
   * 打开新增餐桌表单。
   */
  openAddForm: function () {
    this.setData({
      formVisible: true,
      editingId: null,
      formTitle: '新增餐桌',

      formData: {
        tableCode: '',
        tableName: ''
      }
    });
  },

  /**
   * 打开修改餐桌表单。
   */
  openEditForm: function (event) {
    const tableId = Number(event.currentTarget.dataset.id);

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    const table = this.data.tables.find(function (item) {
      return Number(item.id) === tableId;
    });

    if (!table) {
      wx.showToast({
        title: '没有找到餐桌',
        icon: 'none'
      });

      return;
    }

    this.setData({
      formVisible: true,
      editingId: tableId,
      formTitle: '修改餐桌',

      formData: {
        tableCode: table.tableCode || '',
        tableName: table.tableName || ''
      }
    });
  },

  /**
   * 关闭表单。
   */
  closeForm: function () {
    if (this.data.submitting) {
      return;
    }

    this.setData({
      formVisible: false,
      editingId: null,

      formData: {
        tableCode: '',
        tableName: ''
      }
    });
  },

  /**
   * 阻止点击表单内部时关闭弹窗。
   */
  stopPropagation: function () {
    // 不执行额外操作
  },

  /**
   * 输入餐桌编号。
   */
  inputTableCode: function (event) {
    this.setData({
      'formData.tableCode': event.detail.value
    });
  },

  /**
   * 输入餐桌名称。
   */
  inputTableName: function (event) {
    this.setData({
      'formData.tableName': event.detail.value
    });
  },

  /**
   * 提交新增或修改餐桌。
   */
  submitForm: function () {
    const that = this;

    if (that.data.submitting) {
      return;
    }

    const tableCode = String(that.data.formData.tableCode || '').trim();

    const tableName = String(that.data.formData.tableName || '').trim();

    if (!tableCode) {
      wx.showToast({
        title: '请输入餐桌编号',
        icon: 'none'
      });

      return;
    }

    if (!tableName) {
      wx.showToast({
        title: '请输入餐桌名称',
        icon: 'none'
      });

      return;
    }

    const requestData = {
      tableCode: tableCode,
      tableName: tableName
    };

    const editingId = that.data.editingId;

    that.setData({
      submitting: true
    });

    const requestPromise =
      editingId === null
        ? tableApi.addTable(requestData)
        : tableApi.updateTable(editingId, requestData);

    requestPromise
      .then(function (table) {
        logger.log(editingId === null ? '[餐桌新增成功]' : '[餐桌修改成功]', table);

        that.setData({
          submitting: false,
          formVisible: false,
          editingId: null,

          formData: {
            tableCode: '',
            tableName: ''
          }
        });

        wx.showToast({
          title: editingId === null ? '新增成功' : '修改成功',
          icon: 'success'
        });

        that.loadTablesOnly();
      })
      .catch(function (error) {
        logger.error('[餐桌保存失败]', error);

        that.setData({
          submitting: false
        });

        wx.showToast({
          title: error && error.message ? error.message : '保存失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 不重新验证身份，直接刷新列表。
   */
  loadTablesOnly: function () {
    const that = this;

    that.setData({
      loading: true,
      errorMessage: ''
    });

    tableApi
      .getManageTables()
      .then(function (tables) {
        that.handleTablesLoaded(tables);
      })
      .catch(function (error) {
        const message = error && error.message ? error.message : '餐桌列表刷新失败';

        that.setData({
          loading: false,
          errorMessage: message
        });

        wx.showToast({
          title: message,
          icon: 'none'
        });
      });
  },

  /**
   * 点击停用餐桌。
   */
  handleDown: function (event) {
    const tableId = Number(event.currentTarget.dataset.id);

    const tableCode = String(event.currentTarget.dataset.code || '');

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '停用餐桌',
      content: '停用餐桌 ' + tableCode + ' 后，对应二维码将不能创建堂食订单。确定继续吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeTableStatus(tableId, 'down');
      }
    });
  },

  /**
   * 点击启用餐桌。
   */
  handleUp: function (event) {
    const tableId = Number(event.currentTarget.dataset.id);

    const tableCode = String(event.currentTarget.dataset.code || '');

    if (isNaN(tableId)) {
      wx.showToast({
        title: '餐桌ID无效',
        icon: 'none'
      });

      return;
    }

    if (this.data.operatingId !== null) {
      return;
    }

    const that = this;

    wx.showModal({
      title: '启用餐桌',
      content: '确定重新启用餐桌 ' + tableCode + ' 吗？',

      success: function (result) {
        if (!result.confirm) {
          return;
        }

        that.changeTableStatus(tableId, 'up');
      }
    });
  },

  /**
   * 调用启用或停用接口。
   */
  changeTableStatus: function (tableId, operation) {
    const that = this;

    that.setData({
      operatingId: tableId,
      operatingType: operation
    });

    const requestPromise =
      operation === 'up' ? tableApi.upTable(tableId) : tableApi.downTable(tableId);

    requestPromise
      .then(function (table) {
        logger.log(operation === 'up' ? '[餐桌启用成功]' : '[餐桌停用成功]', table);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: operation === 'up' ? '餐桌已启用' : '餐桌已停用',
          icon: 'success'
        });

        that.loadTablesOnly();
      })
      .catch(function (error) {
        logger.error('[餐桌状态修改失败]', error);

        that.setData({
          operatingId: null,
          operatingType: ''
        });

        wx.showToast({
          title: error && error.message ? error.message : '操作失败',
          icon: 'none',
          duration: 3000
        });
      });
  },

  /**
   * 页面加载失败后重试。
   */
  retryLoad: function () {
    this.checkMerchantAndLoad();
  }
});

function formatTableDate(value) {
  // 保留后端业务日期，避免解析时间时产生时区偏移。
  const match = typeof value === 'string' && value.match(/^\d{4}-\d{2}-\d{2}/);
  return match ? match[0] : '日期未知';
}
