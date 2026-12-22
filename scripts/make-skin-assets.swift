// Scales the generated cockpit pictures to the size used by the app and cuts the magenta out of the frame.
// Usage (from the repository root): swift scripts/make-skin-assets.swift
import AppKit

let source = "docs/design/cockpit/backgrounds/"
let target = "design/src/main/res/drawable-nodpi/"
let width = 1080, height = 1920

for (name, out, key) in [("1-hyperspace", "cockpit_hyperspace.jpg", false), ("2-planet", "cockpit_planet.jpg", false),
                         ("3-frame", "cockpit_frame.png", true)] {
    let image = NSImage(contentsOfFile: source + name + ".jpg")!.cgImage(forProposedRect: nil, context: nil, hints: nil)!
    let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                            space: CGColorSpace(name: CGColorSpace.sRGB)!,
                            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    context.interpolationQuality = .high
    context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
    if key {
        let pixels = context.data!.bindMemory(to: UInt8.self, capacity: width * height * 4)
        for i in stride(from: 0, to: width * height * 4, by: 4) {
            var r = Double(pixels[i]), b = Double(pixels[i + 2])
            let g = Double(pixels[i + 1])
            let magenta = min(r, b) - g
            if magenta <= 20 { continue }
            let alpha = 1 - min(max((magenta - 40) / 150, 0), 1)
            // Removes the magenta light on the edges of the frame.
            r = min(r, g + 20)
            b = min(b, g + 20)
            pixels[i] = UInt8(r * alpha)
            pixels[i + 1] = UInt8(g * alpha)
            pixels[i + 2] = UInt8(b * alpha)
            pixels[i + 3] = UInt8(255 * alpha)
        }
    }
    let bitmap = NSBitmapImageRep(cgImage: context.makeImage()!)
    let data = key ? bitmap.representation(using: .png, properties: [:])!
        : bitmap.representation(using: .jpeg, properties: [.compressionFactor: 0.82])!
    try! data.write(to: URL(fileURLWithPath: target + out))
    print(out, data.count)
}
