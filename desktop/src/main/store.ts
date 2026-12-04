import Store from 'electron-store'

interface AppStore {
  windowWidth: number
  windowHeight: number
  autoStart: boolean
  minimizeToTray: boolean
}

const store = new Store<AppStore>({
  defaults: {
    windowWidth: 1200,
    windowHeight: 800,
    autoStart: false,
    minimizeToTray: true,
  },
})

export default store
