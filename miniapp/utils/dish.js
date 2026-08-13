const requestUtil =
  require('./request');

const config =
  require('../config');

/**
 * 商家查询全部菜品。
 *
 * GET /api/dishes/manage
 */
function getManageDishes() {
  return requestUtil.request({
    url: '/api/dishes/manage',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 顾客查询一个当前可见菜品的详情。
 */
function getDishDetail(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/detail',
    method: 'GET',
    needAuth: false
  });
}

function getPackageSelection(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/package-selection',
    method: 'GET',
    needAuth: false
  });
}

/**
 * 商家查询单个菜品完整资料。
 *
 * GET /api/dishes/manage/{id}
 */
function getManageDishDetail(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/manage/' +
      dishId,
    method: 'GET',
    needAuth: true
  });
}

function getManagePackageConfig(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/manage/' +
      dishId +
      '/package',
    method: 'GET',
    needAuth: true
  });
}

function saveManagePackageConfig(
  dishId,
  packageConfig
) {
  return requestUtil.request({
    url:
      '/api/dishes/manage/' +
      dishId +
      '/package',
    method: 'PUT',
    needAuth: true,
    data: packageConfig
  });
}

/**
 * 商家查询菜品图片。
 */
function getDishImages(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/images',
    method: 'GET',
    needAuth: true
  });
}

/**
 * 商家上传一张菜品图片。
 *
 * wx.uploadFile的响应体是字符串，
 * 需要单独解析后端Result格式。
 */
function uploadDishImage(
  dishId,
  filePath
) {
  if (config.CONFIG_ERROR) {
    return Promise.reject(
      createUploadError(
        config.CONFIG_ERROR,
        0,
        null
      )
    );
  }

  const token =
    wx.getStorageSync('token');

  if (!token) {
    return Promise.reject(
      createUploadError(
        '本地没有Token，请先登录',
        401,
        null
      )
    );
  }

  if (!filePath) {
    return Promise.reject(
      createUploadError(
        '没有找到待上传图片',
        0,
        null
      )
    );
  }

  return new Promise(
    function (resolve, reject) {
      wx.uploadFile({
        url:
          config.BASE_URL +
          '/api/dishes/' +
          dishId +
          '/images',
        filePath: filePath,
        name: 'file',
        header: {
          Authorization:
            'Bearer ' + token
        },

        success: function (res) {
          const statusCode =
            res.statusCode;

          if (statusCode === 401) {
            wx.removeStorageSync('token');
            wx.removeStorageSync('user');
          }

          let responseData = null;

          try {
            responseData =
              typeof res.data === 'string'
                ? JSON.parse(res.data)
                : res.data;
          } catch (error) {
            reject(
              createUploadError(
                '图片上传响应格式错误',
                statusCode,
                res.data
              )
            );

            return;
          }

          const httpSuccess =
            statusCode >= 200 &&
            statusCode < 300;

          if (!httpSuccess) {
            reject(
              createUploadError(
                responseData &&
                  responseData.message
                  ? responseData.message
                  : '图片上传失败',
                statusCode,
                responseData
              )
            );

            return;
          }

          if (
            responseData &&
            responseData.code === 200
          ) {
            resolve(responseData.data);

            return;
          }

          reject(
            createUploadError(
              responseData &&
                responseData.message
                ? responseData.message
                : '图片上传失败',
              statusCode,
              responseData
            )
          );
        },

        fail: function (error) {
          reject(
            createUploadError(
              '图片上传中断，请检查网络后重试',
              0,
              error
            )
          );
        }
      });
    }
  );
}

/**
 * 商家删除一张菜品图片。
 */
function deleteDishImage(
  dishId,
  imageId
) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/images/' +
      imageId,
    method: 'DELETE',
    needAuth: true
  });
}

/**
 * 商家提交图片完整新顺序。
 */
function reorderDishImages(
  dishId,
  imageIds
) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/images/order',
    method: 'PUT',
    needAuth: true,
    data: {
      imageIds: imageIds
    }
  });
}

function createUploadError(
  message,
  statusCode,
  data
) {
  return {
    message:
      message || '图片上传失败',
    statusCode:
      statusCode || 0,
    data: data || null
  };
}

/**
 * 商家新增菜品。
 *
 * POST /api/dishes
 */
function addDish(dishData) {
  return requestUtil.request({
    url: '/api/dishes',
    method: 'POST',
    needAuth: true,
    data: dishData
  });
}

/**
 * 商家修改菜品。
 *
 * PUT /api/dishes/{id}
 */
function updateDish(
  dishId,
  dishData
) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId,
    method: 'PUT',
    needAuth: true,
    data: dishData
  });
}

/**
 * 商家上架菜品。
 *
 * PUT /api/dishes/{id}/up
 */
function upDish(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/up',
    method: 'PUT',
    needAuth: true
  });
}

/**
 * 商家下架菜品。
 *
 * PUT /api/dishes/{id}/down
 */
function downDish(dishId) {
  return requestUtil.request({
    url:
      '/api/dishes/' +
      dishId +
      '/down',
    method: 'PUT',
    needAuth: true
  });
}

module.exports = {
  getDishDetail:
    getDishDetail,

  getPackageSelection:
    getPackageSelection,

  getManageDishes:
    getManageDishes,

  getManageDishDetail:
    getManageDishDetail,

  getManagePackageConfig:
    getManagePackageConfig,

  saveManagePackageConfig:
    saveManagePackageConfig,

  getDishImages:
    getDishImages,

  uploadDishImage:
    uploadDishImage,

  deleteDishImage:
    deleteDishImage,

  reorderDishImages:
    reorderDishImages,

  addDish:
    addDish,

  updateDish:
    updateDish,

  upDish:
    upDish,

  downDish:
    downDish
};
