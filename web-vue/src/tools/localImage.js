// 浏览器只接收常见光栅图片，压缩后统一发送 JPEG
const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];

// 将本地文件读入内存，失败时返回可显示的文件名
function readImage(file) {
  // 文件读取的回调使用具名函数，完成后释放对读取器的引用
  function read(resolve, reject) {
    const reader = new FileReader();
    // FileReader 成功后返回浏览器生成的 Data URL
    function loaded() {
      resolve(reader.result);
    }
    // 读取失败时保留文件名便于用户重选
    function failed() {
      reject(new Error("图片读取失败：" + file.name));
    }
    reader.onload = loaded;
    reader.onerror = failed;
    reader.readAsDataURL(file);
  }
  return new Promise(read);
}

// 使用浏览器解码图像，后续绘制会移除原文件中的附加元数据
function decodeImage(source) {
  // 图片尺寸确定后才进入压缩，损坏文件按加载错误处理
  function decode(resolve, reject) {
    const image = new Image();
    // 返回已经可以绘制的图片对象
    function loaded() {
      resolve(image);
    }
    // 解码失败时结束当前导入
    function failed() {
      reject(new Error("图片格式无法读取"));
    }
    image.onload = loaded;
    image.onerror = failed;
    image.src = source;
  }
  return new Promise(decode);
}

// 读取并检查本地图片，大小与像素上限由使用图片的功能指定
export async function loadLocalImage(file, byteLimit, pixelLimit) {
  if (!file || !IMAGE_TYPES.includes(file.type)) {
    throw new Error("请选择 PNG、JPEG 或 WebP 图片");
  }
  if (!Number.isSafeInteger(file.size) || file.size <= 0) {
    throw new Error("图片文件为空或无法读取");
  }
  if (file.size > byteLimit) {
    throw new Error(
      "单张原图最多 " + byteLimit / 1048576 + " MB",
    );
  }
  const source = await readImage(file);
  const image = await decodeImage(source);
  if (
    image.naturalWidth * image.naturalHeight >
    pixelLimit
  ) {
    throw new Error("图片尺寸过大");
  }
  return image;
}
