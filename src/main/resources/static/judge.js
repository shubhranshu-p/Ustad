import { $ } from '/common.js'

export async function signIn() {
  const login = $('#login')
  const session = (method, body) => fetch('/api/session', {
    method, headers: { 'X-Ustad': '1', 'Content-Type': 'application/json' }, body
  })
  $('#logout').onclick = async () => {
    if (!(await session('DELETE')).ok) return location.reload()
    sessionStorage.removeItem('tutor')
    location.replace('/try.html')
  }
  if ((await session('GET')).ok) return
  login.hidden = false
  await new Promise(resolve => {
    login.onsubmit = async event => {
      event.preventDefault()
      const button = $('button', login)
      button.disabled = true
      try {
        const response = await session('POST', JSON.stringify(Object.fromEntries(new FormData(login))))
        if (!response.ok) throw new Error((await response.json()).error)
        login.reset()
        login.hidden = true
        resolve()
      } catch (error) {
        $('[role=alert]', login).textContent = error.message
      } finally {
        button.disabled = false
      }
    }
  })
}
