import SwiftUI

struct ContentView: View {
    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 12) {
                Text("课表")
                    .font(.largeTitle.bold())
                Text("iOS 端占位")
                    .font(.headline)
                Text("共享模型与端口在 core，Android 实现在 data。当前尚未接入共享框架。")
                    .foregroundStyle(.secondary)
                Spacer()
            }
            .padding()
            .navigationTitle("占位")
        }
    }
}
