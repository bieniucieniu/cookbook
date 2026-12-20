import Shared
import SwiftUI

/// Kotlin `Messenger` messages, one at a time: short ones hide by themselves, ones with an action
/// stay longer, indefinite ones wait for the user. Kotlin waits for `act` / `dismiss` before the next.
@Observable
final class ToastModel {
    private(set) var current: MessageHandle?
    private var subscription: Subscription?
    private var timeout: DispatchWorkItem?

    func start() {
        guard subscription == nil else { return }
        subscription = IosApp.shared.observeMessages { [weak self] message in
            onMain { self?.show(message) }
        }
    }

    func stop() {
        subscription?.cancel()
        subscription = nil
    }

    func act() {
        current?.act()
        hide()
    }

    func dismiss() {
        current?.dismiss()
        hide()
    }

    private func show(_ message: MessageHandle) {
        message.onWithdraw { [weak self] in
            onMain { if self?.current === message { self?.hide() } }
        }
        withAnimation(.spring(duration: 0.35)) { current = message }
        timeout?.cancel()
        guard !message.indefinite else { return }
        let work = DispatchWorkItem { [weak self] in
            if self?.current === message { self?.dismiss() }
        }
        timeout = work
        DispatchQueue.main.asyncAfter(deadline: .now() + (message.action == nil ? 4 : 10), execute: work)
    }

    private func hide() {
        timeout?.cancel()
        withAnimation(.spring(duration: 0.35)) { current = nil }
    }
}

struct ToastView: View {
    let model: ToastModel

    var body: some View {
        if let message = model.current {
            HStack(spacing: 12) {
                Text(message.text)
                    .font(.subheadline)
                    .frame(maxWidth: .infinity, alignment: .leading)
                if let action = message.action {
                    Button(action, action: model.act)
                        .font(.subheadline.weight(.semibold))
                }
                if message.indefinite || message.action != nil {
                    Button(action: model.dismiss) {
                        Image(systemName: "xmark")
                    }
                    .accessibilityLabel("Dismiss")
                    .foregroundStyle(.secondary)
                }
            }
            .padding(.horizontal, 20)
            .padding(.vertical, 14)
            .toastBackground()
            .padding(.horizontal, 16)
            // Above cook mode's bottom toolbar.
            .padding(.bottom, 88)
            .transition(.move(edge: .bottom).combined(with: .opacity))
            .gesture(DragGesture(minimumDistance: 8).onEnded { if $0.translation.height > 0 { model.dismiss() } })
        }
    }
}

private extension View {
    @ViewBuilder
    func toastBackground() -> some View {
        if #available(iOS 26, *) {
            self.glassEffect(.regular, in: .capsule)
        } else {
            self.background(.regularMaterial, in: .capsule)
        }
    }
}
