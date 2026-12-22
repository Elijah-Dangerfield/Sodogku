import XCTest

/// Replays a timed list of gestures (points in screen points) against the installed debug app.
final class DriverTests: XCTestCase {
    struct Step: Decodable { let at: Double; let kind: String; let x: Double; let y: Double; let x2: Double?; let y2: Double?; let hold: Double?; let speed: Double? }
    override func setUp() { continueAfterFailure = true }

    func testReplay() throws {
        let env = ProcessInfo.processInfo.environment
        let steps = try JSONDecoder().decode([Step].self, from: Data(contentsOf: URL(fileURLWithPath: env["STEPS"]!)))
        let app = XCUIApplication(bundleIdentifier: "com.sodogku.Sodogku")
        app.activate()
        let origin = app.coordinate(withNormalizedOffset: .zero)
        func p(_ x: Double, _ y: Double) -> XCUICoordinate { origin.withOffset(CGVector(dx: x, dy: y)) }
        try? "go".write(toFile: env["READY"]!, atomically: true, encoding: .utf8)
        let start = Date()
        var log = ""
        for s in steps {
            let wait = s.at - Date().timeIntervalSince(start)
            if wait > 0 { Thread.sleep(forTimeInterval: wait) }
            log += "\(s.kind) planned \(s.at) began \(Date().timeIntervalSince(start))"
            switch s.kind {
            case "double": p(s.x, s.y).doubleTap()
            case "tap": p(s.x, s.y).tap()
            case "drag": p(s.x, s.y).press(forDuration: s.hold ?? 0.05, thenDragTo: p(s.x2!, s.y2!), withVelocity: XCUIGestureVelocity(s.speed ?? 300), thenHoldForDuration: 0.3)
            default: break
            }
            log += " ended \(Date().timeIntervalSince(start))\n"
        }
        try? log.write(toFile: env["READY"]! + ".log", atomically: true, encoding: .utf8)
        Thread.sleep(forTimeInterval: 0.2)
    }
}
