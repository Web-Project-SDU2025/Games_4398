// 使用传入的随机数接口生成 UUID，兼容普通 HTTP 页面
export function createRequestId(randomSource) {
  if (typeof randomSource.randomUUID === "function") {
    return randomSource.randomUUID();
  }
  // 普通 HTTP 页面仍可读取安全随机字节，按 UUID 格式设置版本与变体
  const bytes = new Uint8Array(16);
  randomSource.getRandomValues(bytes);
  bytes[6] = (bytes[6] & 15) | 64;
  bytes[8] = (bytes[8] & 63) | 128;
  let result = "";
  for (let index = 0; index < bytes.length; index = index + 1) {
    if (index === 4 || index === 6 || index === 8 || index === 10) {
      result = result + "-";
    }
    const digits = bytes[index].toString(16);
    result = result + digits.padStart(2, "0");
  }
  return result;
}
