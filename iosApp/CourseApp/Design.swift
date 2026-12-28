import SwiftUI

extension DateUtils {
    static func shortDate(_ iso: String) -> String {
        guard let date = parseDate(iso) else { return iso }
        let parts = Calendar(identifier: .gregorian).dateComponents([.month, .day], from: date)
        return "\(parts.month ?? 0)/\(parts.day ?? 0)"
    }

    static func minutesOfDay(_ date: Date) -> Int {
        let parts = Calendar(identifier: .gregorian).dateComponents([.hour, .minute], from: date)
        return (parts.hour ?? 0) * 60 + (parts.minute ?? 0)
    }
}

enum Brand {
    static let primary = Color(hex: 0x2F5F7A)
    static let primaryDark = Color(hex: 0x173D53)
    static let lightBackground = Color(hex: 0xFCF8F2)
    static let lightBackgroundBottom = Color(hex: 0xF1F5F7)
    static let darkBackground = Color(hex: 0x111A20)
    static let darkBackgroundBottom = Color(hex: 0x16232B)
    static let warmSurface = Color(hex: 0xFFFCF7)
    static let peach = Color(hex: 0xF5E5DC)
    static let mint = Color(hex: 0xDDEDEA)
    static let red = Color(hex: 0xB84E4E)
    static let green = Color(hex: 0x4F7C5A)
    static let amber = Color(hex: 0x9A7420)
}

struct ScreenBackground: View {
    @Environment(\.colorScheme) private var scheme
    var body: some View {
        LinearGradient(
            colors: scheme == .dark ? [Brand.darkBackground, Brand.darkBackgroundBottom] : [Brand.lightBackground, Brand.lightBackgroundBottom],
            startPoint: .top,
            endPoint: .bottom,
        )
        .ignoresSafeArea()
    }
}

struct CardSurface<Content: View>: View {
    @Environment(\.colorScheme) private var scheme
    var padding: CGFloat = 18
    @ViewBuilder var content: () -> Content

    var body: some View {
        content()
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(scheme == .dark ? Color.white.opacity(0.06) : Color.white.opacity(0.78))
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(scheme == .dark ? Color.white.opacity(0.08) : Color.black.opacity(0.07), lineWidth: 1),
            )
    }
}

struct Pill: View {
    let text: String
    var foreground: Color = Brand.primary
    var background: Color = Brand.mint
    var body: some View {
        Text(text)
            .font(.system(size: 12, weight: .semibold))
            .foregroundStyle(foreground)
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(background, in: Capsule())
    }
}

struct NoticeBanner: View {
    let text: String
    var error = false
    var body: some View {
        Text(text)
            .font(.system(size: 13))
            .foregroundStyle(error ? Brand.red : Brand.primaryDark)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(12)
            .background(
                error ? Color(hex: 0xFCEDEA) : Brand.mint.opacity(0.85),
                in: RoundedRectangle(cornerRadius: 12, style: .continuous),
            )
    }
}

struct SectionLabel: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.system(size: 13, weight: .semibold))
            .foregroundStyle(.secondary)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 6)
    }
}

struct PrimaryButtonStyle: ButtonStyle {
    var fill: Color = Brand.primary
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 16, weight: .semibold))
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background(fill.opacity(configuration.isPressed ? 0.78 : 1), in: Capsule())
    }
}

struct SecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15, weight: .semibold))
            .foregroundStyle(Brand.primary)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 13)
            .background(
                (Color.white.opacity(configuration.isPressed ? 0.5 : 0.8)),
                in: Capsule(),
            )
            .overlay(Capsule().stroke(Brand.primary.opacity(0.25), lineWidth: 1))
    }
}

struct FieldLabel: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(.secondary)
    }
}

struct InputField: View {
    let title: String
    @Binding var text: String
    var keyboard: UIKeyboardType = .default
    var axis: Axis = .horizontal

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            FieldLabel(text: title)
            TextField(title, text: $text, axis: axis)
                .textFieldStyle(.plain)
                .keyboardType(keyboard)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(Color.white.opacity(0.75), in: RoundedRectangle(cornerRadius: 12))
                .overlay(
                    RoundedRectangle(cornerRadius: 12).stroke(Brand.primary.opacity(0.15), lineWidth: 1),
                )
        }
    }
}

struct BackButton: View {
    let title: String
    let action: () -> Void
    var trailing: AnyView? = nil

    var body: some View {
        HStack(spacing: 6) {
            Button(action: action) {
                Image(systemName: "chevron.left")
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(Brand.primaryDark)
                    .frame(width: 36, height: 36, alignment: .leading)
            }
            .buttonStyle(.plain)
            Text(title)
                .font(.system(size: 22, weight: .bold))
                .foregroundStyle(.primary)
            Spacer()
            if let trailing { trailing }
        }
        .padding(.horizontal, 18)
        .padding(.top, 6)
    }
}

struct ToastOverlay: ViewModifier {
    @EnvironmentObject private var model: AppModel
    func body(content: Content) -> some View {
        content.overlay(alignment: .bottom) {
            if let toast = model.toast {
                HStack(spacing: 10) {
                    Text(toast).font(.system(size: 14, weight: .medium)).foregroundStyle(.white)
                    Spacer(minLength: 0)
                    Button { model.toast = nil } label: {
                        Image(systemName: "xmark").foregroundStyle(.white.opacity(0.8))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .background(Color(red: 0.16, green: 0.17, blue: 0.18), in: RoundedRectangle(cornerRadius: 10))
                .padding(.horizontal, 18)
                .padding(.bottom, 80)
                .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: model.toast)
    }
}

extension View {
    func courseAppOverlay() -> some View { modifier(ToastOverlay()) }
}

struct ChoiceChip: View {
    let title: String
    let selected: Bool
    let action: () -> Void
    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(selected ? .white : .primary)
                .padding(.horizontal, 16)
                .padding(.vertical, 8)
                .background(selected ? Brand.primary : Color.white.opacity(0.75), in: Capsule())
                .overlay(Capsule().stroke(selected ? Color.clear : Color.black.opacity(0.1), lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}
