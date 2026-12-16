/**
 * 前端图片压缩工具 —— Canvas 等比缩放 + 降质量，不裁剪画面内容
 */
const MAX_PIXELS = 20_000_000; // 20MP，超过交给后端
const TARGET_KB = 100;

function logCompress(name: string, beforeKB: number, afterKB: number) {
  console.log(`[图片压缩] ${name} 压缩前 ${beforeKB.toFixed(0)}KB → 压缩后 ${afterKB.toFixed(0)}KB`);
}

function compressImage(file: File): Promise<File> {
  const beforeKB = file.size / 1024;
  if (beforeKB <= TARGET_KB) return Promise.resolve(file);

  return new Promise((resolve) => {
    const img = new Image();
    const url = URL.createObjectURL(file);
    img.onload = async () => {
      URL.revokeObjectURL(url);
      const pixels = img.width * img.height;

      // 超 20MP 跳过，留给后端处理
      if (pixels > MAX_PIXELS) {
        logCompress(file.name, beforeKB, beforeKB);
        return resolve(file);
      }

      try {
        const origW = img.width;
        const origH = img.height;

        // 按压缩倍数估算初始质量
        const ratio = beforeKB / TARGET_KB;
        let q = ratio <= 2 ? 0.8 : ratio <= 5 ? 0.5 : ratio <= 10 ? 0.35 : 0.3;

        // 长边从 2000 → 1500 → 1000 → 600 逐级降，直到 ≤100KB
        let blob: Blob | null = null;
        for (const edge of [2000, 1500, 1000, 600]) {
          const longEdge = Math.max(origW, origH);
          const scale = longEdge > edge ? edge / longEdge : 1;
          const w = Math.round(origW * scale);
          const h = Math.round(origH * scale);

          const canvas = document.createElement('canvas');
          canvas.width = w;
          canvas.height = h;
          canvas.getContext('2d')!.drawImage(img, 0, 0, w, h);

          // 先试计算质量，不行就用 0.3
          blob = await canvasToBlob(canvas, q);
          if (blob.size / 1024 > TARGET_KB) {
            blob = await canvasToBlob(canvas, 0.3);
          }
          if (blob.size / 1024 <= TARGET_KB) break;
        }
        blob = blob!;
        logCompress(file.name, beforeKB, blob.size / 1024);
        resolve(blobToFile(blob, file.name));
      } catch {
        resolve(file); // 压缩失败就用原图
      }
    };
    img.src = url;
  });
}

function canvasToBlob(canvas: HTMLCanvasElement, quality: number): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob(
      (blob) => (blob ? resolve(blob) : reject(new Error('toBlob failed'))),
      'image/jpeg',
      quality,
    );
  });
}

function blobToFile(blob: Blob, name: string): File {
  return new File([blob], name.replace(/\.(png|gif|webp|bmp)$/i, '.jpg'), { type: 'image/jpeg' });
}

export { compressImage, MAX_PIXELS };
