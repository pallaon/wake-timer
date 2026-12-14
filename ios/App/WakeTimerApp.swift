import SwiftUI
import WebKit
import WidgetKit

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
        func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
            guard message.frameInfo.isMainFrame, let data = message.body as? [String: Any] else { return }
            switch data["type"] as? String {
            case "save":
                guard let json = data["value"] as? String else { return }
                WakeStore.defaults.set(json, forKey: WakeStore.timerKey)
                WidgetCenter.shared.reloadTimelines(ofKind: WakeStore.widgetKind)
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
