import { loadLocalImage } from "./localImage.js";

// 头像取居中的正方形区域，限制输出尺寸以便快速加载个人资料
const AVATAR_EDGE = 256;
// 单次选择的原图最多八兆字节
const MAX_FILE_BYTES = 8 * 1024 * 1024;
// 限制原图像素数，避免缩放时占用过多内存
const MAX_IMAGE_PIXELS = 20000000;
// 保留头像轮廓和面部细节的 JPEG 压缩质量
const JPEG_QUALITY = 0.85;

// 将本地图片处理成方形 JPEG，同一份结果用于预览和保存
export async function prepareAvatar(file) {
  const image = await loadLocalImage(file, MAX_FILE_BYTES, MAX_IMAGE_PIXELS);
  const side = Math.min(image.naturalWidth, image.naturalHeight);
  const left = (image.naturalWidth - side) / 2;
  const top = (image.naturalHeight - side) / 2;
  const canvas = document.createElement("canvas");
  canvas.width = AVATAR_EDGE;
  canvas.height = AVATAR_EDGE;
  const context = canvas.getContext("2d");
  context.fillStyle = "#ffffff";
  context.fillRect(0, 0, AVATAR_EDGE, AVATAR_EDGE);
  context.drawImage(image, left, top, side, side, 0, 0, AVATAR_EDGE, AVATAR_EDGE);
  return canvas.toDataURL("image/jpeg", JPEG_QUALITY);
}
