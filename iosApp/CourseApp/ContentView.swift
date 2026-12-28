import SwiftUI

struct ContentView: View {
    @StateObject private var model = AppModel()

    private var preferredScheme: ColorScheme? {
        switch model.settings.themeMode {
        case "LIGHT": .light
        case "DARK": .dark
        default: nil
        }
    }

    var body: some View {
        RootView()
            .environmentObject(model)
            .preferredColorScheme(preferredScheme)
    }
}
