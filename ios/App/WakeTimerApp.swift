import SwiftUI
import WebKit
import WidgetKit
import UserNotifications

@main
struct WakeTimerApp: App {
    var body: some Scene {
        WindowGroup {
            TimerPage()
                .background(Color(red: 1, green: 0.976, blue: 0.937).ignoresSafeArea())
        }
    }
}

struct TimerPage: UIViewRepresentable {
    func makeCoordinator() -> Bridge { Bridge() }

    func makeUIView(context: Context) -> WKWebView {
        let configuration = WKWebViewConfiguration()
        let content = configuration.userContentController
        content.add(context.coordinator, name: "timer")
        let stored = WakeStore.defaults.string(forKey: WakeStore.timerKey) ?? "null"
        let payload = Data(stored.utf8).base64EncodedString()
        let script = """
        (() => {
          let value = new TextDecoder().decode(Uint8Array.from(atob('\(payload)'), c => c.charCodeAt(0)))
          const send = event => window.webkit.messageHandlers.timer.postMessage(event)
          window.TimerStore = {
            read: () => value,
            syncStopwatch(value) { send({type:'stopwatch',value}) },
            exportFile(value) { send({type: 'backup', value}) },
            schedule(value) { send({type: 'alerts', value}) },
            save(next) {
              send({type: 'save', value: next})
              value = next
              return true
            },
            keepAwake(active) { send({type: 'awake', value: active}) }
          }
        })()
        """
        content.addUserScript(WKUserScript(source: script, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        let view = WKWebView(frame: .zero, configuration: configuration)
        view.navigationDelegate = context.coordinator
        view.scrollView.contentInsetAdjustmentBehavior = .never
        view.isOpaque = false
        view.backgroundColor = .clear
        if let page = Bundle.main.url(forResource: "index", withExtension: "html") {
            view.loadFileURL(page, allowingReadAccessTo: page)
        }
        return view
    }

    func updateUIView(_ view: WKWebView, context: Context) {}

    static func dismantleUIView(_ view: WKWebView, coordinator: Bridge) {
        view.configuration.userContentController.removeScriptMessageHandler(forName: "timer")
        UIApplication.shared.isIdleTimerDisabled = false
    }

    final class Bridge: NSObject, WKScriptMessageHandler, WKNavigationDelegate {
        private var scheduleID = UUID()

        private func schedule(_ json: String, view: WKWebView?) {
            struct Alert: Decodable {
                let id: Int
                let time: Double
                let title: String
            }
            guard let alerts = try? JSONDecoder().decode([Alert].self, from: Data(json.utf8)) else { return }
            let token = UUID()
            scheduleID = token
            let center = UNUserNotificationCenter.current()
            center.removePendingNotificationRequests(withIdentifiers: ["1", "8", "12", "16"])
            guard !alerts.isEmpty else { return }
            Task { @MainActor in
                let allowed = (try? await center.requestAuthorization(options: [.alert, .sound])) ?? false
                guard token == self.scheduleID else { return }
                let text = allowed ? "휴대폰 알림이 켜져 있어요." : "iPhone 설정에서 알림을 허용해 주세요."
                view?.evaluateJavaScript("document.getElementById('alarmInfo').textContent = '\(text)'", completionHandler: nil)
                guard allowed else { return }
                for alert in alerts {
                    let seconds = alert.time / 1000 - Date().timeIntervalSince1970
                    guard seconds > 0, token == self.scheduleID else { continue }
                    let content = UNMutableNotificationContent()
                    content.title = "기상 타이머"
                    content.body = alert.title
                    content.sound = .default
                    let trigger = UNTimeIntervalNotificationTrigger(timeInterval: seconds, repeats: false)
                    let request = UNNotificationRequest(identifier: String(alert.id), content: content, trigger: trigger)
                    try? await center.add(request)
                }
            }
        }

        private func share(_ json: String, view: WKWebView?) {
            let file = FileManager.default.temporaryDirectory.appendingPathComponent("wake-backup.json")
            guard let view, let root = view.window?.rootViewController,
                  (try? Data(json.utf8).write(to: file, options: .atomic)) != nil else { return }
            let sheet = UIActivityViewController(activityItems: [file], applicationActivities: nil)
            sheet.popoverPresentationController?.sourceView = view
            sheet.popoverPresentationController?.sourceRect = CGRect(x: view.bounds.midX, y: view.bounds.midY,
                                                                      width: 1, height: 1)
            root.present(sheet, animated: true)
        }

        func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.frameInfo.isMainFrame, let data = message.body as? [String: Any] else { return }
            switch data["type"] as? String {
            case "stopwatch":
                guard let json = data["value"] as? String,
                      WakeStore.defaults.string(forKey: "stopwatch") != json else { return }
                WakeStore.defaults.set(json, forKey: "stopwatch")
                WidgetCenter.shared.reloadTimelines(ofKind: WakeStore.widgetKind)
            case "save":
                guard let json = data["value"] as? String else { return }
                WakeStore.defaults.set(json, forKey: WakeStore.timerKey)
                WidgetCenter.shared.reloadTimelines(ofKind: WakeStore.widgetKind)
            case "alerts":
                if let json = data["value"] as? String { schedule(json, view: message.webView) }
            case "backup":
                if let json = data["value"] as? String { share(json, view: message.webView) }
            case "awake":
                UIApplication.shared.isIdleTimerDisabled = data["value"] as? Bool ?? false
            default:
                break
            }
        }

        func webView(_ view: WKWebView, decidePolicyFor action: WKNavigationAction,
                     decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            let url = action.request.url
            decisionHandler(url?.isFileURL == true && url?.lastPathComponent == "index.html" ? .allow : .cancel)
        }
    }
}
