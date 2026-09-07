const MAX_WIDTH_UNITS = 16;
const LINE_WIDTH_UNITS = 8;

/**
 * 分类名称显示宽度：
 * ASCII半角字符计1，中文、全角字符和Emoji等计2。
 */
function getCharacterWidth(character) {
  if (!character || character === '\n' || character === '\r') {
    return 0;
  }

  return character.codePointAt(0) <= 0x7f
    ? 1
    : 2;
}

function measureWidth(value) {
  return Array.from(normalizeLineBreaks(value))
    .reduce(function (total, character) {
      return total + getCharacterWidth(character);
    }, 0);
}

function normalizeLineBreaks(value) {
  return String(value || '')
    .replace(/\r\n/g, '\n')
    .replace(/\r/g, '\n');
}

/**
 * 截取到指定显示宽度，供输入框即时限制使用。
 */
function truncateToWidth(value, maxWidth) {
  const characters =
    Array.from(normalizeLineBreaks(value));
  let result = '';
  let usedWidth = 0;

  for (
    let index = 0;
    index < characters.length;
    index += 1
  ) {
    const character = characters[index];
    const characterWidth =
      getCharacterWidth(character);

    if (
      usedWidth + characterWidth > maxWidth
    ) {
      break;
    }

    result += character;
    usedWidth += characterWidth;
  }

  return result;
}

/**
 * 限制分类输入内容，同时保留一个合法的手动换行。
 * 未换行时允许总宽度16；手动换行后每行最多8。
 */
function limitInput(value) {
  const characters =
    Array.from(normalizeLineBreaks(value));
  let result = '';
  let totalWidth = 0;
  let currentLineWidth = 0;
  let lineIndex = 0;

  for (
    let index = 0;
    index < characters.length;
    index += 1
  ) {
    const character = characters[index];

    if (character === '\n') {
      if (
        lineIndex > 0 ||
        currentLineWidth === 0 ||
        currentLineWidth > LINE_WIDTH_UNITS
      ) {
        continue;
      }

      result += '\n';
      lineIndex = 1;
      currentLineWidth = 0;
      continue;
    }

    const characterWidth =
      getCharacterWidth(character);

    if (
      totalWidth + characterWidth >
        MAX_WIDTH_UNITS
    ) {
      break;
    }

    if (
      lineIndex > 0 &&
      currentLineWidth + characterWidth >
        LINE_WIDTH_UNITS
    ) {
      break;
    }

    result += character;
    totalWidth += characterWidth;
    currentLineWidth += characterWidth;
  }

  return result;
}

function hasValidManualLines(value) {
  const normalizedValue =
    normalizeLineBreaks(value);
  const lines = normalizedValue.split('\n');

  if (lines.length === 1) {
    return true;
  }

  return (
    lines.length === 2 &&
    lines[0].trim() !== '' &&
    lines[1].trim() !== '' &&
    measureWidth(lines[0]) <= LINE_WIDTH_UNITS &&
    measureWidth(lines[1]) <= LINE_WIDTH_UNITS
  );
}

/**
 * 左侧分类栏每行最多8个宽度单位，最多两行。
 */
function splitDisplayLines(value) {
  const normalizedValue =
    normalizeLineBreaks(value);

  if (normalizedValue.indexOf('\n') >= 0) {
    return normalizedValue
      .split('\n')
      .slice(0, 2)
      .map(function (line) {
        return truncateToWidth(
          line,
          LINE_WIDTH_UNITS
        );
      });
  }

  const limitedValue = truncateToWidth(
    normalizedValue,
    MAX_WIDTH_UNITS
  );
  const characters = Array.from(limitedValue);
  const lines = [];
  let currentLine = '';
  let currentWidth = 0;

  characters.forEach(function (character) {
    const characterWidth =
      getCharacterWidth(character);

    if (
      currentLine &&
      currentWidth + characterWidth >
        LINE_WIDTH_UNITS
    ) {
      lines.push(currentLine);
      currentLine = '';
      currentWidth = 0;
    }

    currentLine += character;
    currentWidth += characterWidth;
  });

  if (currentLine || lines.length === 0) {
    lines.push(currentLine);
  }

  return lines.slice(0, 2);
}

module.exports = {
  MAX_WIDTH_UNITS: MAX_WIDTH_UNITS,
  LINE_WIDTH_UNITS: LINE_WIDTH_UNITS,
  measureWidth: measureWidth,
  truncateToWidth: truncateToWidth,
  limitInput: limitInput,
  hasValidManualLines: hasValidManualLines,
  splitDisplayLines: splitDisplayLines
};
