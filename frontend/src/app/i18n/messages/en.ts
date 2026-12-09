/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import type { Messages } from '../types'

/** 骨組みの文言（英語）。 */
export const en: Messages = {
  'app.name': 'MasterSmith',
  'app.loading': 'Loading',
  'app.noValue': '(No value)',
  'app.noValueSpoken': 'No value',
  'startupError.heading': 'The application could not start',
  'home.title': 'Home',
  'home.retry': 'Try again',
  'notFound.heading': 'Page not found',
  'notFound.description':
    'The page you are looking for does not exist or you are not allowed to view it.',
  'notFound.home': 'Go to home',
  'adminForbidden.heading': 'Administration',
  'adminForbidden.message': 'You do not have permission to use this page.',
  'adminForbidden.home': 'Back to home',
  'nav.home': 'Home',
  'nav.business': 'Business',
  'nav.admin': 'Administration',
  'nav.untitled': '(Untitled)',
  'nav.loadFailed': 'Could not load the business menu',
  'nav.mainMenu': 'Main menu',
  'nav.expand': 'Expand {{label}}',
  'nav.collapse': 'Collapse {{label}}',
  'nav.containsCurrent': '{{label}} (contains the current page)',
  'nav.admin.dsl': 'DSL',
  'nav.admin.invitations': 'User invitations',
  'nav.admin.users': 'Users',
  'nav.admin.roles': 'Roles',
  'nav.admin.groups': 'Groups',
  'nav.admin.roleTransfer': 'Permission transfer',
  'topbar.collapseSidebar': 'Collapse the sidebar',
  'topbar.expandSidebar': 'Expand the sidebar',
  'topbar.userMenu': '{{initials}}: Menu for {{name}}',
  'topbar.userMenuNoInitials': 'Menu for {{name}}',
  'topbar.myPermissions': 'My permissions',
  'topbar.preferences': 'Preferences',
  'topbar.password': 'Change password',
  'topbar.logout': 'Log out',
  'display.language': 'Display language',
  'display.theme.system': 'Match OS',
  'display.theme.light': 'Light',
  'display.theme.dark': 'Dark',
  'display.fontSize.sm': 'Small',
  'display.fontSize.md': 'Medium',
  'display.fontSize.lg': 'Large',
  'displayTime.loading': 'Loading',
  'displayTime.unavailable': 'Time unavailable',
  'displayTime.loadFailed': 'Could not load the display time zone. Times cannot be shown.',
  'displayTime.reload': 'Load again',
  'common.close': 'Close',
  'common.cancel': 'Cancel',
  'common.dismiss': 'Dismiss',
  'common.stay': 'Stay',
  'common.leave': 'Leave',
  'common.unsavedTitle': 'Unsaved changes',
  'common.unsavedMessage': 'You have unsaved changes. If you leave, the changes will be lost.',
  'common.slow': 'This is taking a while. Please wait.',
  'common.actions': 'Actions',
  'common.actionsFor': '{{label}}: {{row}}',
  'table.previousPage': 'Previous',
  'table.nextPage': 'Next',
  'table.selectAllRows': 'Select all rows',
  'table.selectRow': 'Select row',
  'table.empty': 'No data',
  'table.pageStatus': 'Page {{page}} of {{totalPages}} ({{totalCount}} items)',
  'table.toggleRowDetail': 'Toggle details',
  'workRole.label': 'Work role',
  'workRole.trigger': 'Work role: {{name}}',
  'workRole.none': 'No work role',
  'workRole.switched': 'Switched the work role to {{name}}',
  'workRole.failed': 'Could not switch the work role. Your assignments may have changed.',
  'workRole.loadFailed': 'Could not load the work role',
  'workRole.loading': 'Work role: loading',
  'workRole.loadFailedShort': 'Work role: could not load',
  'workRole.noneName': 'none',
  'workRole.inUse': '{{name}} (in use)',
  'workRole.nothingToSwitch': 'Nothing to switch to',
  'workRole.onlyOne': '{{name}} is the only role assigned to you, so there is nothing to switch to',
  'workRole.noRole': 'No work role to choose',
  'workRole.noRoleDescription': 'No role is assigned to you. Ask an administrator.',
  'workRole.viewPermissions': 'View my permissions',
  'home.description':
    'Welcome to MasterSmith. Choose a feature below or from the menu on the left.',
  'home.navFailed': 'Could not load the business menu.',
  'home.notConfigured': 'No business menu has been set up.',
  'home.nothingVisible':
    'There is no business menu to show. Your work role has no tables you may view.',
  'home.noRole': 'No role is assigned to you. Ask an administrator.',
  'workRole.line': 'Work role: {{name}}',
}
