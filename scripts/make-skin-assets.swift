// Scales the generated cockpit backgrounds to the size used by the app.
// Usage (from the repository root): swift scripts/make-skin-assets.swift
import AppKit

let source = "docs/design/cockpit/backgrounds/"
let target = "design/src/main/res/drawable-nodpi/"
let width = 1080, height = 1920

for (name, out) in [("1-hyperspace", "cockpit_hyperspace.jpg"), ("2-planet", "cockpit_planet.jpg")] {
    let image = NSImage(contentsOfFile: source + name + ".jpg")!.cgImage(forProposedRect: nil, context: nil, hints: nil)!
    let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                            space: CGColorSpace(name: CGColorSpace.sRGB)!,
                            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
    context.interpolationQuality = .high
    context.draw(image, in: CGRect(x: 0, y: 0, width: width, height: height))
    let bitmap = NSBitmapImageRep(cgImage: context.makeImage()!)
    let data = bitmap.representation(using: .jpeg, properties: [.compressionFactor: 0.82])!
    try! data.write(to: URL(fileURLWithPath: target + out))
    print(out, data.count)
}
