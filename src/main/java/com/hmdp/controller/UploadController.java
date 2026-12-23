package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.utils.AssertUtils;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class UploadController {
  private final Path root;

  public UploadController(@Value("${petcare.upload-dir:./data/uploads}") String dir) {
    root = Paths.get(dir).toAbsolutePath().normalize();
  }

  @PostMapping("/upload/blog")
  public Result image(@RequestParam("file") MultipartFile file) throws IOException {
    AssertUtils.check(!file.isEmpty() && file.getSize() <= 5 * 1024 * 1024, "图片不能为空且不能大于5MB");
    var image = ImageIO.read(file.getInputStream());
    AssertUtils.check(image != null, "请上传有效的PNG或JPEG图片");
    Files.createDirectories(root);
    String name = UUID.randomUUID() + ".png";
    ImageIO.write(image, "png", root.resolve(name).toFile());
    return Result.ok("/uploads/" + name);
  }

  @GetMapping("/uploads/{name}")
  public ResponseEntity<Resource> read(@PathVariable String name) {
    if (!name.matches("[a-f0-9-]{36}\\.png")) return ResponseEntity.notFound().build();
    Path p = root.resolve(name).normalize();
    if (!p.startsWith(root) || !Files.isRegularFile(p)) return ResponseEntity.notFound().build();
    return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(new FileSystemResource(p));
  }
}
