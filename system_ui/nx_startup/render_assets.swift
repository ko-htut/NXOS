import AppKit
import Foundation
import ImageIO
import UniformTypeIdentifiers

guard CommandLine.arguments.count == 3 else { fatalError("render_assets.swift generatedDir outputDir") }
let generated = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
let output = URL(fileURLWithPath: CommandLine.arguments[2], isDirectory: true)

func render(_ source: URL, _ destination: URL) throws {
    guard let image = NSImage(contentsOf: source),
          let bitmap = NSBitmapImageRep(bitmapDataPlanes: nil, pixelsWide: 540, pixelsHigh: 1168,
                                       bitsPerSample: 8, samplesPerPixel: 4, hasAlpha: true,
                                       isPlanar: false, colorSpaceName: .deviceRGB,
                                       bytesPerRow: 0, bitsPerPixel: 0),
          let context = NSGraphicsContext(bitmapImageRep: bitmap) else { fatalError("SVG render failed") }
    NSGraphicsContext.saveGraphicsState(); NSGraphicsContext.current = context
    image.draw(in: NSRect(x: 0, y: 0, width: 540, height: 1168), from: .zero,
               operation: .sourceOver, fraction: 1)
    context.flushGraphics(); NSGraphicsContext.restoreGraphicsState()
    try bitmap.representation(using: .png, properties: [:])!.write(to: destination)
}

let fm = FileManager.default
var frames: [URL] = []
for part in ["part0", "part1"] {
    let folder = generated.appendingPathComponent(part, isDirectory: true)
    let vectors = try fm.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)
        .filter { $0.pathExtension == "svg" }.sorted { $0.lastPathComponent < $1.lastPathComponent }
    for vector in vectors {
        let png = vector.deletingPathExtension().appendingPathExtension("png")
        try render(vector, png); frames.append(png)
    }
}
for name in ["nx-lock-wallpaper", "nx-boot-poster"] {
    try render(output.appendingPathComponent(name+".svg"), output.appendingPathComponent(name+".png"))
}

let gif = output.appendingPathComponent("nx-boot-preview.gif")
guard let destination = CGImageDestinationCreateWithURL(gif as CFURL, UTType.gif.identifier as CFString,
                                                       frames.count, nil) else { fatalError("GIF destination") }
CGImageDestinationSetProperties(destination, [kCGImagePropertyGIFDictionary:
    [kCGImagePropertyGIFLoopCount: 0]] as CFDictionary)
for frame in frames {
    guard let source = CGImageSourceCreateWithURL(frame as CFURL, nil),
          let image = CGImageSourceCreateImageAtIndex(source, 0, nil),
          let bitmap = CGContext(data: nil, width: 270, height: 584, bitsPerComponent: 8,
                                 bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(),
                                 bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { fatalError("GIF frame") }
    bitmap.interpolationQuality = .high
    bitmap.draw(image, in: CGRect(x: 0, y: 0, width: 270, height: 584))
    CGImageDestinationAddImage(destination, bitmap.makeImage()!,
        [kCGImagePropertyGIFDictionary: [kCGImagePropertyGIFDelayTime: 1.0/30.0,
                                       kCGImagePropertyGIFUnclampedDelayTime: 1.0/30.0]] as CFDictionary)
}
guard CGImageDestinationFinalize(destination) else { fatalError("GIF finalize") }
print("Rendered \(frames.count) 540x1168 PNG frames and 270x584 GIF preview")
