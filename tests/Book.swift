// SPDX-License-Identifier: GPL-3.0-or-later
import AppKit
var rect = CGRect(x:0,y:0,width:600,height:800)
let c=CGContext(URL(fileURLWithPath:CommandLine.arguments[1]) as CFURL,mediaBox:&rect,nil)!
for i in 1...24 {
 c.beginPDFPage(nil)
 NSGraphicsContext.current=NSGraphicsContext(cgContext:c,flipped:false)
 ("InkDroid    /    OFFLINE READING TEST" as NSString).draw(at:NSPoint(x:50,y:710),withAttributes:[.font:NSFont.systemFont(ofSize:18)])
 ("Page \(i)" as NSString).draw(at:NSPoint(x:50,y:480),withAttributes:[.font:NSFont.boldSystemFont(ofSize:92)])
 ("Tap the right edge to turn the page.\nClose the book and reopen it to test resume." as NSString).draw(at:NSPoint(x:50,y:340),withAttributes:[.font:NSFont.systemFont(ofSize:21)])
 c.endPDFPage()
}
c.closePDF()
