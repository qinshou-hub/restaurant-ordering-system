/** OCR 结果展示：坐标转换、分类匹配和填入文字处理，不调用付费接口。 */
function normalizeText(value) {
  return String(value || '')
    .replace(/[\s\u3000]/g, '')
    .toLowerCase();
}

/** 中文跨行直接连接，英文单词边界补空格，保留识别正文。 */
function normalizeFillText(value) {
  return String(value || '')
    .split(/\r?\n/)
    .reduce(function (result, line) {
      const next = line.trim();
      if (!next) return result;
      const space = /[A-Za-z0-9]/.test(result.slice(-1)) && /[A-Za-z0-9]/.test(next.charAt(0));
      return result + (space ? ' ' : '') + next;
    }, '');
}

function normalizeBlocks(blocks, imageSize, categories) {
  return (Array.isArray(blocks) ? blocks : [])
    .filter(Boolean)
    .map(function (block, index) {
      const text = String(block.text || '').trim();
      const coordinates = ['x', 'y', 'width', 'height'].map(function (key) {
        return block[key] === null || block[key] === undefined ? NaN : Number(block[key]);
      });
      const x = coordinates[0],
        y = coordinates[1],
        width = coordinates[2],
        height = coordinates[3];
      const hasBounds =
        imageSize.width > 0 &&
        imageSize.height > 0 &&
        coordinates.every(Number.isFinite) &&
        x >= 0 &&
        y >= 0 &&
        x < imageSize.width &&
        y < imageSize.height &&
        width > 0 &&
        height > 0;
      const left = hasBounds ? (x / imageSize.width) * 100 : 0;
      const top = hasBounds ? (y / imageSize.height) * 100 : 0;
      const categoryIndex = categories.findIndex(function (category) {
        return normalizeText(category.name) === normalizeText(text);
      });
      const fillText = String(block.fillText || normalizeFillText(text)).trim();
      return Object.assign({}, block, {
        index: index,
        text: text,
        fillText: fillText,
        overlayText: fillText,
        confidenceText:
          Number(block.confidence) > 0
            ? Math.round(Math.min(1, Number(block.confidence)) * 100) + '%'
            : '',
        matchedCategoryIndex: categoryIndex,
        matchedCategoryName: categoryIndex >= 0 ? categories[categoryIndex].name : '',
        hasBounds: hasBounds,
        overlayStyle: hasBounds
          ? 'left:' +
            left +
            '%;top:' +
            top +
            '%;width:' +
            Math.min(100 - left, (width / imageSize.width) * 100) +
            '%;min-height:' +
            Math.min(100 - top, (height / imageSize.height) * 100) +
            '%;'
          : ''
      });
    })
    .filter(function (block) {
      return Boolean(block.text);
    });
}

module.exports = {
  normalizeText: normalizeText,
  normalizeFillText: normalizeFillText,
  normalizeBlocks: normalizeBlocks
};
