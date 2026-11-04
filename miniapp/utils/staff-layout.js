/** 后台统一显示尺度：窄屏保持原有比例，宽屏以短边计算并限制最大字号。 */
function measure(size) {
  const width = Math.max(1, Number(size && size.windowWidth) || 375);
  const height = Math.max(1, Number(size && size.windowHeight) || 667);
  const wide = width >= 900 || width > height;
  return {
    staffUnit: Math.min(width, height, 450) / 750,
    staffWide: wide,
    staffColumns: wide ? 4 : 2
  };
}

function update(page, size) {
  let dimensions = size;
  if (!dimensions) {
    try { dimensions = wx.getWindowInfo ? wx.getWindowInfo() : wx.getSystemInfoSync(); }
    catch (error) { dimensions = {}; }
  }
  page.setData(measure(dimensions));
}

function resize(page, event) {
  // 拖动使用测量时的像素坐标；窗口变化后放弃本次拖动，保留已保存顺序。
  if (page.data.categoryDrag && page.cancelCategoryDrag) page.cancelCategoryDrag();
  if (page.data.packageOptionDrag && page.cancelPackageOptionDrag) page.cancelPackageOptionDrag();
  if (page.data.sorting && page.cancelFeatureSort) page.cancelFeatureSort();
  if (page.data.ocrZoomVisible && page.closeOcrZoom) page.closeOcrZoom();
  update(page, event && event.size);
  if (page.onStaffResize) page.onStaffResize();
}

module.exports = { measure: measure, update: update, resize: resize };
