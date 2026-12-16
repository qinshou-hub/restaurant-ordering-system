/** 菜品接口：资料、套餐、图片与 OCR 请求统一经过网络层。 */
const requestUtil = require('./request');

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
    url: '/api/dishes/' + dishId + '/detail',
    method: 'GET',
    needAuth: false
  });
}

function getPackageSelection(dishId) {
  return requestUtil.request({
    url: '/api/dishes/' + dishId + '/package-selection',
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
    url: '/api/dishes/manage/' + dishId,
    method: 'GET',
    needAuth: true
  });
}

function getManagePackageConfig(dishId) {
  return requestUtil.request({
    url: '/api/dishes/manage/' + dishId + '/package',
    method: 'GET',
    needAuth: true
  });
}

function saveManagePackageConfig(dishId, packageConfig) {
  return requestUtil.request({
    url: '/api/dishes/manage/' + dishId + '/package',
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
    url: '/api/dishes/' + dishId + '/images',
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
function uploadDishImage(dishId, filePath) {
  return requestUtil.upload({
    url: '/api/dishes/' + dishId + '/images',
    filePath: filePath
  });
}

/** OCR 使用临时资料图片，不加入菜品相册。 */
function recognizeDishText(filePath) {
  return requestUtil.upload({
    url: '/api/ocr/recognize',
    filePath: filePath,
    name: 'image',
    errorMessage: '文字识别请求中断，请检查网络后重试'
  });
}

/**
 * 商家删除一张菜品图片。
 */
function deleteDishImage(dishId, imageId) {
  return requestUtil.request({
    url: '/api/dishes/' + dishId + '/images/' + imageId,
    method: 'DELETE',
    needAuth: true
  });
}

/**
 * 商家提交图片完整新顺序。
 */
function reorderDishImages(dishId, imageIds) {
  return requestUtil.request({
    url: '/api/dishes/' + dishId + '/images/order',
    method: 'PUT',
    needAuth: true,
    data: {
      imageIds: imageIds
    }
  });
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
function updateDish(dishId, dishData) {
  return requestUtil.request({
    url: '/api/dishes/' + dishId,
    method: 'PUT',
    needAuth: true,
    data: dishData
  });
}

/** 下载菜品批量导入模板并校验服务器返回的文件名。 */
function downloadImportTemplate() {
  return requestUtil
    .download({
      url: '/api/dishes/manage/import/template',
      includeFileName: true
    })
    .then(function (file) {
      if (
        !file.fileName ||
        file.fileName.length > 100 ||
        !/\.xlsx$/i.test(file.fileName) ||
        /[\\/:*?"<>|\x00-\x1f\x7f]/.test(file.fileName)
      ) {
        requestUtil.removeTemporaryFile(file.filePath);
        throw new Error('无法取得有效模板文件名，请重启后端后重试');
      }
      return file;
    });
}

/** 上传填写后的 XLSX，由后端整批校验并原子导入。 */
function importDishesFile(filePath) {
  return requestUtil.upload({
    url: '/api/dishes/manage/import',
    filePath: filePath,
    name: 'file',
    errorMessage: '菜品导入请求中断，请检查网络后重试'
  });
}

/**
 * 商家上架菜品。
 *
 * PUT /api/dishes/{id}/up
 */
function upDish(dishId) {
  return requestUtil.request({
    url: '/api/dishes/' + dishId + '/up',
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
    url: '/api/dishes/' + dishId + '/down',
    method: 'PUT',
    needAuth: true
  });
}

module.exports = {
  getDishDetail: getDishDetail,

  getPackageSelection: getPackageSelection,

  getManageDishes: getManageDishes,

  getManageDishDetail: getManageDishDetail,

  getManagePackageConfig: getManagePackageConfig,

  saveManagePackageConfig: saveManagePackageConfig,

  getDishImages: getDishImages,

  uploadDishImage: uploadDishImage,

  recognizeDishText: recognizeDishText,

  deleteDishImage: deleteDishImage,

  reorderDishImages: reorderDishImages,

  addDish: addDish,

  updateDish: updateDish,

  downloadImportTemplate: downloadImportTemplate,

  importDishesFile: importDishesFile,

  upDish: upDish,

  downDish: downDish
};
