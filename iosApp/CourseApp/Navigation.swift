import SwiftUI

struct RouteDestination: View {
    let route: AppRoute

    var body: some View {
        switch route {
        case .settings:
            SettingsHomeView()
        case .timetables:
            TimetableVersionsView()
        case .timetableEditor(let sourceId, let editId):
            TimetableEditorView(sourceId: sourceId, editId: editId)
        case .periodSchedules:
            PeriodSchedulesView()
        case .periodEditor(let sourceId, let editId):
            PeriodEditorView(sourceId: sourceId, editId: editId)
        case .byo:
            ByoConfigView()
        case .adaptHelp:
            AdaptHelpView()
        case .importRoot:
            ImportRootView()
        case .importSchools:
            ImportSchoolsView()
        case .importPaste:
            ImportPasteView()
        case .importByo(let useScreenshot):
            ByoImportView(startWithScreenshot: useScreenshot)
        case .importReview:
            ImportReviewView()
        case .courseEditor(let editId):
            CourseEditorView(editId: editId)
        case .zhengWeb(let adapterId):
            ZhengWebScreen(adapterId: adapterId)
        }
    }
}
