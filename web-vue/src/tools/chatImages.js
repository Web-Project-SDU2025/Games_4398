import { createRequestId } from "../../games/runtime/web/request-id.mjs";
import { loadLocalImage } from "./localImage.js";

// 图片先在浏览器缩放与压缩，单次请求的数量和体积与后端保持一致
export const CHAT_IMAGE_LIMITS = {
  count: 4,
  sourceBytes: 8388608,
  imageBytes: 262144,
  totalBytes: 786432,
  maximumEdge: 1280,
  maximumPixels: 20000000,
  quality: 0.72,
  previewEdge: 160,
  shrinkRatio: 0.75,
};

// 等比缩小图像并铺设白底，透明 PNG 转 JPEG 后保持内容清晰
function compress(image, edge) {
  const scale = Math.min(
    1,
    edge / Math.max(image.naturalWidth, image.naturalHeight),
  );
  const canvas = document.createElement("canvas");
  canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
  canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
  const context = canvas.getContext("2d");
  context.fillStyle = "#ffffff";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(image, 0, 0, canvas.width, canvas.height);
  return canvas.toDataURL("image/jpeg", CHAT_IMAGE_LIMITS.quality);
}

// 计算 Base64 原始字节数，供压缩和总请求体检查共用
export function imageBytes(source) {
  const comma = source.indexOf(",");
  const encoded = source.substring(comma + 1);
  let padding = 0;
  if (encoded.endsWith("==")) {
    padding = 2;
  } else if (encoded.endsWith("=")) {
    padding = 1;
  }
  return Math.floor((encoded.length * 3) / 4) - padding;
}

// 导入一张图片，体积过大时继续缩小，结果包含发送图和历史缩略图
export async function prepareChatImage(file) {
  const image = await loadLocalImage(file, CHAT_IMAGE_LIMITS.sourceBytes, CHAT_IMAGE_LIMITS.maximumPixels);
  let edge = CHAT_IMAGE_LIMITS.maximumEdge;
  let encoded = compress(image, edge);
  while (imageBytes(encoded) > CHAT_IMAGE_LIMITS.imageBytes) {
    edge = Math.floor(edge * CHAT_IMAGE_LIMITS.shrinkRatio);
    encoded = compress(image, edge);
  }
  return {
    id: createRequestId(crypto),
    name: file.name,
    source: encoded,
    preview: compress(image, CHAT_IMAGE_LIMITS.previewEdge),
  };
}
